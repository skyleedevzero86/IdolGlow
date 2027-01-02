package com.sleekydz86.idolglow.eventinfo.domain

data class EventSearchDrift(
    val expected: Int,
    val indexedActive: Int,
    val missing: List<EventSearchDocument>,
    val versionMismatch: List<EventSearchDocument>,
    val contentMismatch: List<EventSearchDocument>,
    val orphans: List<EventSearchDocument>,
) {
    val total: Int get() = missing.size + versionMismatch.size + contentMismatch.size + orphans.size

    val toReindex: List<EventSearchDocument> get() = missing + versionMismatch + contentMismatch

    val toHide: List<EventSearchDocument> get() = orphans.map { it.copy(status = EventSearchDocument.DELETED) }

    companion object {
        fun between(
            expected: List<EventSearchDocument>,
            indexed: List<EventSearchDocument>,
        ): EventSearchDrift {
            val indexedById = indexed.associateBy { it.globalId }
            val expectedIds = expected.map { it.globalId }.toSet()
            val (present, missing) = expected.partition { it.globalId in indexedById }
            val (sameVersion, versionMismatch) =
                present.partition { indexedById.getValue(it.globalId).metaVersion == it.metaVersion }
            return EventSearchDrift(
                expected = expected.size,
                indexedActive = indexed.count { it.status == EventMasterStatus.ACTIVE.name },
                missing = missing,
                versionMismatch = versionMismatch,
                contentMismatch = sameVersion.filter { indexedById.getValue(it.globalId) != it },
                orphans =
                    indexed.filter { it.globalId !in expectedIds && it.status != EventSearchDocument.DELETED },
            )
        }
    }
}
