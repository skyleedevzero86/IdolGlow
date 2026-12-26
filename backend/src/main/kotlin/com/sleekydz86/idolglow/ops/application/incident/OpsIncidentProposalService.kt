package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class OpsIncidentProposalService(
    private val collector: IncidentEvidenceCollector,
    private val analyzer: OpsIncidentAnalyzer,
    private val parser: OpsProposalParser,
    private val rules: DeadLetterProposalRules,
    private val txService: OpsIncidentProposalTxService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Suppress("ReturnCount")
    fun analyze(incidentId: Long) {
        if (!txService.canStart(incidentId)) return
        val evidence = collector.collect()
        val startedAt = txService.recordEvidence(incidentId, evidence) ?: return
        if (evidence.pendingDeadLetters.isEmpty()) {
            txService.conclude(incidentId, startedAt, ProposalDecision.Rejected(OpsNoProposalReason.NO_PENDING), null)
            return
        }
        when (val answer = analyzer.ask(evidence)) {
            is LlmAnswer.Failed ->
                txService.conclude(incidentId, startedAt, ProposalDecision.Rejected(answer.reason), null)
            is LlmAnswer.Text ->
                txService.conclude(incidentId, startedAt, decide(incidentId, answer.text, evidence), answer.provider)
            LlmAnswer.Interrupted ->
                log.warn("장애 분석이 중단돼 결론을 남기지 않습니다. incidentId={} startedAt={}", incidentId, startedAt)
        }
    }

    private fun decide(
        incidentId: Long,
        text: String,
        evidence: IncidentEvidence,
    ): ProposalDecision = parser.parse(text, evidence.pendingIds(), rules.activeIdsExcept(incidentId))
}
