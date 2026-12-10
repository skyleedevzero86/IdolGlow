package com.sleekydz86.idolglow.archive.domain

data class ArchiveChangeSnapshot(
    val title: String = "",
    val summary: String? = null,
    val tags: List<String> = emptyList(),
    val group: String = "",
    val subMenu: String? = null,
    val membersOnly: Boolean = false,
)

data class ArchiveChangeMessage(
    val eventId: String = "",
    val changeType: String = "",
    val targetType: String = "",
    val targetId: Long = 0,
    val version: Long = 0,
    val schemaVersion: Int = SCHEMA_VERSION,
    val occurredAt: String = "",
    val snapshot: ArchiveChangeSnapshot? = null,
) {
    fun messageKey(): String = "$targetType:$targetId"

    companion object {
        const val SCHEMA_VERSION: Int = 1
    }
}
