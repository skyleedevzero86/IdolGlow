package com.sleekydz86.idolglow.ops.application.incident

import java.time.LocalDateTime

enum class EvidenceSource {
    DB,
    METRIC,
    PROBE,
    LOG,
}

data class IncidentEvidenceItem(
    val source: EvidenceSource,
    val name: String,
    val value: String,
    val collectedAt: LocalDateTime,
)

data class IncidentDeadLetterEvidence(
    val id: Long,
    val consumerName: String,
    val errorType: String?,
    val failedAt: LocalDateTime,
)

data class IncidentEvidence(
    val collectedAt: LocalDateTime,
    val items: List<IncidentEvidenceItem>,
    val pendingDeadLetters: List<IncidentDeadLetterEvidence>,
) {
    fun pendingIds(): Set<Long> = pendingDeadLetters.map { it.id }.toSet()
}
