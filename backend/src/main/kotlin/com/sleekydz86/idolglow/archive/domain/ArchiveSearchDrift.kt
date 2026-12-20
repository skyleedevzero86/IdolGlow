package com.sleekydz86.idolglow.archive.domain

data class ArchiveSearchDrift(
    val expected: Int,
    val indexedLive: Int,
    val missing: List<ArchiveSearchDocument>,
    val versionMismatch: List<ArchiveSearchDocument>,
    val translationMismatch: List<ArchiveSearchDocument>,
    val orphans: List<ArchiveIndexedEntry>,
) {
    val total: Int get() = missing.size + versionMismatch.size + translationMismatch.size + orphans.size

    val toReindex: List<ArchiveSearchDocument> get() = missing + versionMismatch + translationMismatch

    companion object {
        fun between(
            expected: List<ArchiveSearchDocument>,
            indexed: List<ArchiveIndexedEntry>,
        ): ArchiveSearchDrift {
            val indexedByKey = indexed.associateBy { it.targetType to it.targetId }
            val expectedKeys = expected.map { it.targetType to it.targetId }.toSet()
            val pairs = expected.map { it to indexedByKey[it.targetType to it.targetId] }
            return ArchiveSearchDrift(
                expected = expected.size,
                indexedLive = indexed.count { !it.deleted },
                missing = pairs.filter { (_, entry) -> entry == null || entry.deleted }.map { it.first },
                versionMismatch =
                    pairs
                        .filter { (document, entry) ->
                            entry != null && !entry.deleted && entry.version != document.version
                        }
                        .map { it.first },
                translationMismatch =
                    pairs
                        .filter { (document, entry) ->
                            entry != null &&
                                !entry.deleted &&
                                entry.version == document.version &&
                                entry.translationHash != document.translationHash
                        }.map { it.first },
                orphans = indexed.filter { !it.deleted && (it.targetType to it.targetId) !in expectedKeys },
            )
        }
    }
}
