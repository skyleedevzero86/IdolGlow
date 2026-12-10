package com.sleekydz86.idolglow.archive.domain

data class ArchiveSearchDocument(
    val targetType: ArchiveTargetType,
    val targetId: Long,
    val version: Long,
    val deleted: Boolean,
    val snapshot: ArchiveChangeSnapshot?,
) {
    val documentId: String get() = "${targetType.name}-$targetId"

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

enum class ArchiveSearchIndexOutcome {
    INDEXED,
    STALE,
}
