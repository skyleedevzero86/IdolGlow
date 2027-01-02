package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDrift

data class EventSearchDriftSample(
    val kind: String,
    val globalIds: List<String>,
)

data class EventSearchReconcileResult(
    val expected: Int,
    val indexedActive: Int,
    val missing: Int,
    val versionMismatch: Int,
    val contentMismatch: Int,
    val orphan: Int,
    val samples: List<EventSearchDriftSample>,
) {
    fun counts(): Map<String, Int> =
        mapOf(
            KIND_MISSING to missing,
            KIND_VERSION to versionMismatch,
            KIND_CONTENT to contentMismatch,
            KIND_ORPHAN to orphan,
        )

    companion object {
        const val KIND_MISSING: String = "missing"
        const val KIND_VERSION: String = "version"
        const val KIND_CONTENT: String = "content"
        const val KIND_ORPHAN: String = "orphan"
        private const val SAMPLE_LIMIT: Int = 20

        fun of(drift: EventSearchDrift): EventSearchReconcileResult =
            EventSearchReconcileResult(
                expected = drift.expected,
                indexedActive = drift.indexedActive,
                missing = drift.missing.size,
                versionMismatch = drift.versionMismatch.size,
                contentMismatch = drift.contentMismatch.size,
                orphan = drift.orphans.size,
                samples =
                    listOf(
                        sample(KIND_MISSING, drift.missing),
                        sample(KIND_VERSION, drift.versionMismatch),
                        sample(KIND_CONTENT, drift.contentMismatch),
                        sample(KIND_ORPHAN, drift.orphans),
                    ),
            )

        private fun sample(
            kind: String,
            documents: List<EventSearchDocument>,
        ): EventSearchDriftSample = EventSearchDriftSample(kind, documents.take(SAMPLE_LIMIT).map { it.globalId })
    }
}

data class EventSearchRepairResult(
    val before: EventSearchReconcileResult,
    val after: EventSearchReconcileResult,
    val reindexed: Int,
    val markedDeleted: Int,
    val unresolved: Int,
    val elapsedMs: Long,
)
