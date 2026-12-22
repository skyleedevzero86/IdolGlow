package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.ops.application.port.OpsChangeHandler
import com.sleekydz86.idolglow.ops.application.port.OpsChangeRequestPort
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsIncidentStatus
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.LocalDateTime

data class OpsRecoveryQueued(
    val jobId: Long,
)

@Component
class ArchiveDeadLetterReprocessChangeHandler(
    private val rules: DeadLetterProposalRules,
    private val opsIncidentPort: OpsIncidentPort,
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
    private val opsChangeRequestPort: OpsChangeRequestPort,
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val eventPublisher: ApplicationEventPublisher,
) : OpsChangeHandler {
    override val type: String = DeadLetterProposalRules.TYPE

    override fun canonicalTarget(target: String): String = rules.targetOf(rules.incidentIdOf(target))

    override fun lockTarget(target: String) {
        opsIncidentPort.findByIdForUpdate(rules.incidentIdOf(target))
    }

    override fun auditNote(payload: String): String = "deadLetterIds=${rules.idsOf(payload).joinToString(",")}"

    override fun validate(
        target: String,
        payload: String,
    ) {
        val incident = lockedIncidentOf(target)
        require(incident.status == OpsIncidentStatus.OPEN) { "열린 장애 기록에만 복구를 요청할 수 있습니다. incidentId=${incident.id}" }
        require(opsChangeRequestPort.findOpen(type, listOf(target)).isEmpty()) {
            "이 장애 기록에 끝나지 않은 복구 요청이 있습니다. incidentId=${incident.id}"
        }
        rules.problemOf(incident.id, rules.idsOf(payload))?.let { reason ->
            throw IllegalArgumentException("복구 대상 실패 건이 올바르지 않습니다. reason=$reason incidentId=${incident.id}")
        }
    }

    override fun onRequested(
        target: String,
        payload: String,
        requestId: Long,
    ) {
        val incident = lockedIncidentOf(target)
        val ids = rules.idsOf(payload)
        incident.requestManually(requestId, ids)
        opsIncidentPort.save(incident)
        val detail = "request=$requestId deadLetterIds=${ids.joinToString(",")}"
        val userId = authenticatedUserIdResolver.resolveRequired()
        val event = OpsIncidentEvent.user(incident.id, userId, "MANUAL_REQUESTED", detail, LocalDateTime.now())
        opsIncidentPort.saveEvent(event)
    }

    override fun snapshot(target: String): String {
        val incident = incidentOf(target)
        return "incident=${incident.id} status=${incident.status} proposed=${incident.proposedDeadLetterIds.orEmpty()}"
    }

    override fun apply(
        target: String,
        payload: String,
    ) {
        val incident = incidentOf(target)
        val ids = rules.idsOf(payload)
        val requestId = approvedRequestId(target)
        val now = opsRecoveryJobPort.dbNow()
        val job =
            opsRecoveryJobPort.create(
                OpsRecoveryJob(
                    changeRequestId = requestId,
                    incidentId = incident.id,
                    appliedByUserId = authenticatedUserIdResolver.resolveRequired(),
                    nextAttemptAt = now,
                ),
                ids,
            )
        incident.startExecution(job.id, requestId, ids)
        opsIncidentPort.save(incident)
        val queued = OpsIncidentEvent.system(incident.id, "EXECUTION_QUEUED", "job=${job.id}", LocalDateTime.now())
        opsIncidentPort.saveEvent(queued)
        eventPublisher.publishEvent(OpsRecoveryQueued(job.id))
    }

    override fun revert(
        target: String,
        beforeSnapshot: String,
    ): Unit = throw IllegalStateException("되돌릴 수 없는 운영 변경입니다. 실패 건 다시 처리는 되돌리지 않습니다.")

    private fun approvedRequestId(target: String): Long =
        opsIncidentPort.findRequestIdWithoutJob(type, target).singleOrNull()
            ?: throw IllegalStateException("적용할 복구 요청을 하나로 정할 수 없습니다. target=$target")

    private fun lockedIncidentOf(target: String): OpsIncident {
        val incidentId = rules.incidentIdOf(target)
        return opsIncidentPort.findByIdForUpdate(incidentId)
            ?: throw IllegalArgumentException("장애 기록을 찾을 수 없습니다. incidentId=$incidentId")
    }

    private fun incidentOf(target: String): OpsIncident {
        val incidentId = rules.incidentIdOf(target)
        return opsIncidentPort.findById(incidentId)
            ?: throw IllegalArgumentException("장애 기록을 찾을 수 없습니다. incidentId=$incidentId")
    }
}
