package com.sleekydz86.idolglow.global.infrastructure.stream

enum class StreamKind(
    val tag: String,
    val enabledProperty: String,
    val outboxTable: String,
    val deadLetterTable: String,
    val typeColumn: String,
    val targetColumn: String,
) {
    EVENT(
        tag = "event",
        enabledProperty = "app.event-meta.stream.enabled",
        outboxTable = "event_outbox",
        deadLetterTable = "event_meta_dead_letter",
        typeColumn = "event_type",
        targetColumn = "aggregate_id",
    ),
    ARCHIVE(
        tag = "archive",
        enabledProperty = "app.archive.stream.enabled",
        outboxTable = "archive_outbox",
        deadLetterTable = "archive_dead_letter",
        typeColumn = "CONCAT(target_type, ':', change_type)",
        targetColumn = "CONCAT(target_id, '')",
    ),
}
