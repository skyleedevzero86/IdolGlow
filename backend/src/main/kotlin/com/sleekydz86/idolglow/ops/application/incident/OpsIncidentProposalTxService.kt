package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.OpsChangeCommand
import com.sleekydz86.idolglow.ops.application.OpsChangeCommandService
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentAnalysis
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class OpsIncidentProposalTxService(
    private val opsIncidentPort: OpsIncidentPort,
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
    private val opsChangeCommandService: OpsChangeCommandService,
    private val rules: DeadLetterProposalRules,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun canStart(incidentId: Long): Boolean =
        opsIncidentPort.findById(incidentId)?.canAnalyze(opsRecoveryJobPort.dbNow()) == true

    @Transactional
    fun recordEvidence(
        incidentId: Long,
        evidence: IncidentEvidence,
    ): LocalDateTime? {
        val incident = opsIncidentPort.findByIdForUpdate(incidentId)
        val startedAt = opsRecoveryJobPort.dbNow()
        if (incident == null || !incident.canAnalyze(startedAt)) return null
        incident.recordEvidence(objectMapper.writeValueAsString(evidence), startedAt)
        opsIncidentPort.save(incident)
        val detail = "items=${evidence.items.size} pending=${evidence.pendingDeadLetters.size}"
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incidentId, "EVIDENCE", detail, startedAt))
        return startedAt
    }

    @Transactional
    fun conclude(
        incidentId: Long,
        startedAt: LocalDateTime,
        decision: ProposalDecision,
        provider: String?,
    ) {
        val incident = lockedAnalysis(incidentId, startedAt) ?: return
        val analysis = OpsIncidentAnalysis(decision.cause, provider, opsRecoveryJobPort.dbNow())
        val problem = (decision as? ProposalDecision.Proposal)?.let { rules.problemOf(incidentId, it.deadLetterIds) }
        when {
            decision is ProposalDecision.Rejected -> noProposal(incident, analysis, decision.reason)
            problem != null -> noProposal(incident, analysis, problem)
            else -> propose(incident, analysis, (decision as ProposalDecision.Proposal).deadLetterIds)
        }
    }

    private fun propose(
        incident: OpsIncident,
        analysis: OpsIncidentAnalysis,
        deadLetterIds: List<Long>,
    ) {
        val request =
            opsChangeCommandService.requestBySystem(
                OpsChangeCommand(
                    type = DeadLetterProposalRules.TYPE,
                    target = rules.targetOf(incident.id),
                    payload = rules.payloadOf(deadLetterIds),
                    kind = OpsActorKind.AGENT,
                    agentName = AGENT_NAME,
                ),
            )
        incident.propose(analysis, deadLetterIds, request.id)
        opsIncidentPort.save(incident)
        val detail = "request=${request.id} deadLetterIds=${deadLetterIds.joinToString(",")}"
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incident.id, "PROPOSED", detail, analysis.at))
    }

    private fun noProposal(
        incident: OpsIncident,
        analysis: OpsIncidentAnalysis,
        reason: OpsNoProposalReason,
    ) {
        incident.markNoProposal(analysis, reason)
        opsIncidentPort.save(incident)
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incident.id, "NO_PROPOSAL", "reason=$reason", analysis.at))
    }

    private fun lockedAnalysis(
        incidentId: Long,
        startedAt: LocalDateTime,
    ): OpsIncident? {
        val incident = opsIncidentPort.findByIdForUpdate(incidentId)
        if (incident?.isAnalysisOf(startedAt) == true) return incident
        log.warn(
            "지금 맡은 분석이 아니라서 결과를 저장하지 않습니다. incidentId={} startedAt={} currentStartedAt={} status={}",
            incidentId,
            startedAt,
            incident?.evidenceCollectedAt,
            incident?.status,
        )
        return null
    }

    companion object {
        const val AGENT_NAME: String = "ops-ai"
    }
}
