package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class OpsIncidentProposalService(
    private val opsIncidentPort: OpsIncidentPort,
    private val collector: IncidentEvidenceCollector,
    private val analyzer: OpsIncidentAnalyzer,
    private val parser: OpsProposalParser,
    private val rules: DeadLetterProposalRules,
    private val txService: OpsIncidentProposalTxService,
) {
    @Suppress("ReturnCount")
    fun analyze(incidentId: Long) {
        val incident = opsIncidentPort.findById(incidentId) ?: return
        if (!incident.canAnalyze(LocalDateTime.now())) return
        val evidence = collector.collect()
        if (!txService.recordEvidence(incidentId, evidence)) return
        if (evidence.pendingDeadLetters.isEmpty()) {
            txService.conclude(incidentId, ProposalDecision.Rejected(OpsNoProposalReason.NO_PENDING), null)
            return
        }
        when (val answer = analyzer.ask(evidence)) {
            is LlmAnswer.Failed -> txService.conclude(incidentId, ProposalDecision.Rejected(answer.reason), null)
            is LlmAnswer.Text ->
                txService.conclude(incidentId, decide(incidentId, answer.text, evidence), answer.provider)
        }
    }

    private fun decide(
        incidentId: Long,
        text: String,
        evidence: IncidentEvidence,
    ): ProposalDecision = parser.parse(text, evidence.pendingIds(), rules.activeIdsExcept(incidentId))
}
