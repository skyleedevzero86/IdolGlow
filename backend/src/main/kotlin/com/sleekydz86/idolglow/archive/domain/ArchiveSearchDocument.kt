package com.sleekydz86.idolglow.archive.domain

import java.security.MessageDigest

data class ArchiveSearchDocument(
    val targetType: ArchiveTargetType,
    val targetId: Long,
    val version: Long,
    val deleted: Boolean,
    val snapshot: ArchiveChangeSnapshot?,
    val translations: Map<String, ArchiveSearchTranslation> = emptyMap(),
) {
    val documentId: String get() = "${targetType.name}-$targetId"

    val translationHash: String get() = ArchiveSearchTranslation.hashOf(translations)

    fun withTranslations(found: Map<String, ArchiveSearchTranslation>): ArchiveSearchDocument =
        if (deleted) this else copy(translations = found)

    companion object {
        fun of(message: ArchiveChangeMessage): ArchiveSearchDocument {
            val deleted = ArchiveChangeType.valueOf(message.changeType) == ArchiveChangeType.DELETED
            if (!deleted) requireNotNull(message.snapshot) { "아카이브 변경에 내용이 없습니다. eventId=${message.eventId}" }
            return ArchiveSearchDocument(
                targetType = ArchiveTargetType.valueOf(message.targetType),
                targetId = message.targetId,
                version = message.version,
                deleted = deleted,
                snapshot = message.snapshot.takeIf { !deleted },
            )
        }
    }
}

data class ArchiveSearchHit(
    val targetType: ArchiveTargetType,
    val targetId: Long,
    val snapshot: ArchiveChangeSnapshot,
)

data class ArchiveSearchTranslation(
    val title: String?,
    val summary: String?,
) {
    companion object {
        val LOCALES: List<String> = listOf("en", "ja", "zh")
        private const val HASH_LENGTH: Int = 16

        fun hashOf(translations: Map<String, ArchiveSearchTranslation>): String {
            if (translations.isEmpty()) return ""
            val canonical =
                translations.entries
                    .sortedBy { it.key }
                    .joinToString("\n") { (locale, text) ->
                        listOf(locale, text.title.orEmpty(), text.summary.orEmpty()).joinToString("\u0000")
                    }
            val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(HASH_LENGTH)
        }
    }
}

data class ArchiveIndexedEntry(
    val targetType: ArchiveTargetType,
    val targetId: Long,
    val version: Long,
    val deleted: Boolean,
    val translationHash: String,
)

enum class ArchiveSearchIndexOutcome {
    INDEXED,
    STALE,
}
