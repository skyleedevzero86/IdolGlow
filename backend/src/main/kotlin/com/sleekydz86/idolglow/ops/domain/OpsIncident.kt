package com.sleekydz86.idolglow.ops.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.LocalDateTime

@Suppress("TooManyFunctions")
@Entity
@Table(
    name = "ops_incident",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ops_incident_alert", columnNames = ["rule_uid", "fingerprint", "starts_at"]),
    ],
    indexes = [Index(name = "idx_ops_incident_status", columnList = "status, id")],
)
class OpsIncident(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "rule_uid", nullable = false, length = 80)
    val ruleUid: String,
    @Column(nullable = false, length = 64)
    val fingerprint: String,
    @Column(name = "starts_at", nullable = false)
    val startsAt: LocalDateTime,
    @Column(name = "alert_name", nullable = false, length = 200)
    val alertName: String,
    @Column(name = "last_received_at", nullable = false)
    var lastReceivedAt: LocalDateTime,
) : BaseEntity() {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: OpsIncidentStatus = OpsIncidentStatus.OPEN
        private set

    @Column(name = "receive_count", nullable = false)
    var receiveCount: Int = 1
        private set

    @Column(name = "alert_resolved_at")
    var alertResolvedAt: LocalDateTime? = null
        private set

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "evidence_json")
    var evidenceJson: String? = null
        private set

    @Column(name = "evidence_collected_at")
    var evidenceCollectedAt: LocalDateTime? = null
        private set

    @Column(name = "analysis_cause", length = CAUSE_MAX)
    var analysisCause: String? = null
        private set

    @Column(name = "analysis_provider", length = 40)
    var analysisProvider: String? = null
        private set

    @Column(name = "analyzed_at")
    var analyzedAt: LocalDateTime? = null
        private set

    @Enumerated(EnumType.STRING)
    @Column(name = "no_proposal_reason", length = 40)
    var noProposalReason: OpsNoProposalReason? = null
        private set

    @Column(name = "proposed_dead_letter_ids", length = 200)
    var proposedDeadLetterIds: String? = null
        private set

    @Column(name = "change_request_id")
    var changeRequestId: Long? = null
        private set

    @Column(name = "recovery_job_id")
    var recoveryJobId: Long? = null
        private set

    @Enumerated(EnumType.STRING)
    @Column(name = "verify_result", length = 20)
    var verifyResult: OpsVerifyResult? = null
        private set

    @Column(name = "verified_at")
    var verifiedAt: LocalDateTime? = null
        private set

    fun receivedAgain(at: LocalDateTime) {
        receiveCount += 1
        lastReceivedAt = at
    }

    fun markAlertResolved(at: LocalDateTime) {
        alertResolvedAt = at
    }

    fun recordEvidence(
        json: String,
        at: LocalDateTime,
    ) {
        requireStatus(OpsIncidentStatus.OPEN)
        evidenceJson = json
        evidenceCollectedAt = at
    }

    fun canAnalyze(now: LocalDateTime): Boolean =
        status == OpsIncidentStatus.OPEN &&
            !isAnalyzing(now) &&
            analyzedAt.let { it == null || !it.isAfter(now.minusMinutes(REANALYZE_MINUTES)) }

    fun isAnalysisOf(startedAt: LocalDateTime): Boolean =
        status == OpsIncidentStatus.OPEN && evidenceCollectedAt == startedAt

    fun propose(
        analysis: OpsIncidentAnalysis,
        deadLetterIds: List<Long>,
        requestId: Long,
    ) {
        requireStatus(OpsIncidentStatus.OPEN)
        recordAnalysis(analysis)
        noProposalReason = null
        proposedDeadLetterIds = deadLetterIds.joinToString(",")
        changeRequestId = requestId
        status = OpsIncidentStatus.PROPOSED
    }

    fun markNoProposal(
        analysis: OpsIncidentAnalysis,
        reason: OpsNoProposalReason,
    ) {
        requireStatus(OpsIncidentStatus.OPEN)
        recordAnalysis(analysis)
        noProposalReason = reason
    }

    fun requestManually(
        requestId: Long,
        deadLetterIds: List<Long>,
    ) {
        requireStatus(OpsIncidentStatus.OPEN)
        proposedDeadLetterIds = deadLetterIds.joinToString(",")
        changeRequestId = requestId
        status = OpsIncidentStatus.PROPOSED
    }

    fun reopen() {
        check(status == OpsIncidentStatus.PROPOSED || status == OpsIncidentStatus.EXECUTING) {
            "다시 열 수 없는 장애 기록 상태입니다. status=$status incidentId=$id"
        }
        status = OpsIncidentStatus.OPEN
    }

    fun startExecution(
        jobId: Long,
        requestId: Long,
        deadLetterIds: List<Long>,
    ) {
        check(status == OpsIncidentStatus.OPEN || status == OpsIncidentStatus.PROPOSED) {
            "실행을 시작할 수 없는 장애 기록 상태입니다. status=$status incidentId=$id"
        }
        changeRequestId = requestId
        proposedDeadLetterIds = deadLetterIds.joinToString(",")
        recoveryJobId = jobId
        status = OpsIncidentStatus.EXECUTING
    }

    fun finishVerification(
        result: OpsVerifyResult,
        at: LocalDateTime,
    ) {
        requireStatus(OpsIncidentStatus.EXECUTING)
        verifyResult = result
        verifiedAt = at
        status = if (result == OpsVerifyResult.VERIFIED) OpsIncidentStatus.RESOLVED else OpsIncidentStatus.OPEN
    }

    fun proposedIds(): List<Long> = proposedDeadLetterIds.orEmpty().split(",").mapNotNull { it.trim().toLongOrNull() }

    private fun isAnalyzing(now: LocalDateTime): Boolean {
        val startedAt = evidenceCollectedAt ?: return false
        val concluded = analyzedAt?.isBefore(startedAt) == false
        return !concluded && startedAt.isAfter(now.minusMinutes(ANALYSIS_HOLD_MINUTES))
    }

    private fun recordAnalysis(analysis: OpsIncidentAnalysis) {
        analysisCause = analysis.cause?.take(CAUSE_MAX)
        analysisProvider = analysis.provider
        analyzedAt = analysis.at
    }

    private fun requireStatus(expected: OpsIncidentStatus) {
        check(status == expected) { "장애 기록 상태가 맞지 않습니다. status=$status expected=$expected incidentId=$id" }
    }

    companion object {
        const val CAUSE_MAX: Int = 1000
        private const val REANALYZE_MINUTES: Long = 10
        private const val ANALYSIS_HOLD_MINUTES: Long = 2
    }
}

data class OpsIncidentAnalysis(
    val cause: String?,
    val provider: String?,
    val at: LocalDateTime,
)
