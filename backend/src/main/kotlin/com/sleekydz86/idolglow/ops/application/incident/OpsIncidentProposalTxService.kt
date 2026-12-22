package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.OpsChangeCommand
import com.sleekydz86.idolglow.ops.application.OpsChangeCommandService
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentAnalysis
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class OpsIncidentProposalTxService(
    private val opsIncidentPort: OpsIncidentPort,
    private val opsChangeCommandService: OpsChangeCommandService,
    private val rules: DeadLetterProposalRules,
    private val objectMapper: ObjectMapper,
) {
    @Transactional
    fun recordEvidence(
        incidentId: Long,
        evidence: IncidentEvidence,
    ): Boolean {
        val incident = lockedOpen(incidentId) ?: return false
        incident.recordEvidence(objectMapper.writeValueAsString(evidence), evidence.collectedAt)
        opsIncidentPort.save(incident)
        val detail = "items=${evidence.items.size} pending=${evidence.pendingDeadLetters.size}"
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incidentId, "EVIDENCE", detail, evidence.collectedAt))
        return true
    }

    @Transactional
    fun conclude(
        incidentId: Long,
        decision: ProposalDecision,
        provider: String?,
    ) {
        val incident = lockedOpen(incidentId) ?: return
        val analysis = OpsIncidentAnalysis(decision.cause, provider, LocalDateTime.now())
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

    private fun lockedOpen(incidentId: Long): OpsIncident? =
        opsIncidentPort.findByIdForUpdate(incidentId)?.takeIf { it.canAnalyze(LocalDateTime.now()) }

    companion object {
        const val AGENT_NAME: String = "ops-ai"
    }
}
