package com.sleekydz86.idolglow.global.infrastructure.stream

import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime
import java.util.UUID

class StreamRowSeed(
    private val jdbcTemplate: JdbcTemplate,
) {
    fun eventOutbox(
        createdAt: LocalDateTime,
        sentAt: LocalDateTime? = null,
        aggregateId: String = UUID.randomUUID().toString(),
    ): String {
        val eventId = UUID.randomUUID().toString()
        jdbcTemplate.update(
            "insert into event_outbox (event_id, aggregate_id, event_type, meta_version, payload, schema_version, " +
                "sent_at, created_at, updated_at) values (?, ?, 'UPDATED', 1, ?, 1, ?, ?, ?)",
            eventId,
            aggregateId,
            SECRET_PAYLOAD,
            sentAt,
            createdAt,
            createdAt,
        )
        return eventId
    }

    fun archiveOutbox(
        createdAt: LocalDateTime,
        targetId: Long,
        sentAt: LocalDateTime? = null,
    ): String {
        val eventId = UUID.randomUUID().toString()
        jdbcTemplate.update(
            "insert into archive_outbox (event_id, target_type, target_id, change_type, version, payload, " +
                "schema_version, sent_at, created_at, updated_at) values (?, 'SCHOOL', ?, 'UPDATED', 1, ?, 1, ?, ?, ?)",
            eventId,
            targetId,
            SECRET_PAYLOAD,
            sentAt,
            createdAt,
            createdAt,
        )
        return eventId
    }

    fun deadLetter(
        table: String,
        reprocessedAt: LocalDateTime? = null,
    ) {
        val now = LocalDateTime.now()
        jdbcTemplate.update(
            "insert into $table (consumer_name, event_id, payload, error_type, failed_at, reprocessed_at, " +
                "created_at, updated_at) values ('seed-consumer', ?, ?, 'java.lang.IllegalStateException', ?, ?, ?, ?)",
            UUID.randomUUID().toString(),
            SECRET_PAYLOAD,
            now,
            reprocessedAt,
            now,
            now,
        )
    }

    fun clean() {
        listOf("event_outbox", "archive_outbox", "event_meta_dead_letter", "archive_dead_letter")
            .forEach { jdbcTemplate.update("delete from $it") }
    }

    companion object {
        const val SECRET_PAYLOAD: String = "{\"snapshot\":\"payload-must-not-leak\"}"
    }
}
