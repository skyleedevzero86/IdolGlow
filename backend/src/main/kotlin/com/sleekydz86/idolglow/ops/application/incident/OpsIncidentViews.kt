package com.sleekydz86.idolglow.ops.application.incident

import java.time.LocalDateTime

data class OpsIncidentSummaryView(
    val id: Long,
    val alertName: String,
    val ruleUid: String,
    val status: String,
    val startsAt: LocalDateTime,
    val receiveCount: Int,
    val alertResolvedAt: LocalDateTime?,
    val noProposalReason: String?,
    val changeRequestId: Long?,
    val changeRequestStatus: String?,
    val recoveryOutcome: String?,
    val verifyResult: String?,
)

data class OpsIncidentItemView(
    val deadLetterId: Long,
    val status: String,
    val errorType: String?,
)

data class OpsIncidentEventView(
    val eventType: String,
    val actor: String,
    val detail: String?,
    val createdAt: LocalDateTime,
)

data class OpsIncidentRecoveryView(
    val jobId: Long,
    val status: String,
    val attempts: Int,
    val outcome: String?,
    val failureReason: String?,
    val finishedAt: LocalDateTime?,
    val items: List<OpsIncidentItemView>,
)

data class OpsIncidentDetailView(
    val summary: OpsIncidentSummaryView,
    val evidenceJson: String?,
    val evidenceCollectedAt: LocalDateTime?,
    val aiCause: String?,
    val aiProvider: String?,
    val analyzedAt: LocalDateTime?,
    val proposedDeadLetterIds: List<Long>,
    val recovery: OpsIncidentRecoveryView?,
    val verifiedAt: LocalDateTime?,
    val events: List<OpsIncidentEventView>,
)
