package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.port.OpsChangeRequestPort
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.domain.OpsChangeRequest
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class OpsIncidentQueryService(
    private val opsIncidentPort: OpsIncidentPort,
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
    private val opsChangeRequestPort: OpsChangeRequestPort,
    private val rules: DeadLetterProposalRules,
) {
    @Transactional(readOnly = true)
    fun list(): List<OpsIncidentSummaryView> {
        val incidents = opsIncidentPort.findRecent()
        val requestStatuses = opsIncidentPort.requestStatuses(incidents.mapNotNull { it.changeRequestId })
        val openRequests = openRequestsOf(incidents)
        return incidents.map { summaryOf(it, requestStatuses, openRequests, jobOf(it)) }
    }

    @Transactional(readOnly = true)
    fun detail(id: Long): OpsIncidentDetailView {
        val incident =
            opsIncidentPort.findById(id) ?: throw IllegalArgumentException("장애 기록을 찾을 수 없습니다. incidentId=$id")
        val job = jobOf(incident)
        val requestStatuses = opsIncidentPort.requestStatuses(listOfNotNull(incident.changeRequestId))
        return OpsIncidentDetailView(
            summary = summaryOf(incident, requestStatuses, openRequestsOf(listOf(incident)), job),
            evidenceJson = incident.evidenceJson,
            evidenceCollectedAt = incident.evidenceCollectedAt,
            aiCause = incident.analysisCause,
            aiProvider = incident.analysisProvider,
            analyzedAt = incident.analyzedAt,
            proposedDeadLetterIds = incident.proposedIds(),
            recovery = job?.let(::recoveryOf),
            verifiedAt = incident.verifiedAt,
            events =
                opsIncidentPort.findEvents(id).map {
                    OpsIncidentEventView(it.eventType, it.actor, it.detail, it.createdAt)
                },
        )
    }

    private fun openRequestsOf(incidents: List<OpsIncident>): Map<String, OpsChangeRequest> {
        val unlinkedTargets = incidents.filter { it.changeRequestId == null }.map { rules.targetOf(it.id) }
        return opsChangeRequestPort.findOpen(DeadLetterProposalRules.TYPE, unlinkedTargets).associateBy { it.target }
    }

    private fun jobOf(incident: OpsIncident): OpsRecoveryJob? =
        incident.recoveryJobId?.let(opsRecoveryJobPort::findById)

    private fun recoveryOf(job: OpsRecoveryJob): OpsIncidentRecoveryView =
        OpsIncidentRecoveryView(
            jobId = job.id,
            status = job.status.name,
            attempts = job.attempts,
            outcome = job.outcome?.name,
            failureReason = job.failureReason,
            finishedAt = job.finishedAt,
            items =
                opsRecoveryJobPort.findItems(job.id).map {
                    OpsIncidentItemView(it.deadLetterId, it.status.name, it.errorType)
                },
        )

    private fun summaryOf(
        incident: OpsIncident,
        requestStatuses: Map<Long, String>,
        openRequests: Map<String, OpsChangeRequest>,
        job: OpsRecoveryJob?,
    ): OpsIncidentSummaryView {
        val unlinked = openRequests[rules.targetOf(incident.id)].takeIf { incident.changeRequestId == null }
        return OpsIncidentSummaryView(
            id = incident.id,
            alertName = incident.alertName,
            ruleUid = incident.ruleUid,
            status = incident.status.name,
            startsAt = incident.startsAt,
            receiveCount = incident.receiveCount,
            alertResolvedAt = incident.alertResolvedAt,
            noProposalReason = incident.noProposalReason?.name,
            changeRequestId = incident.changeRequestId ?: unlinked?.id,
            changeRequestStatus = incident.changeRequestId?.let(requestStatuses::get) ?: unlinked?.status?.name,
            recoveryOutcome = job?.outcome?.name,
            verifyResult = incident.verifyResult?.name,
        )
    }
}
