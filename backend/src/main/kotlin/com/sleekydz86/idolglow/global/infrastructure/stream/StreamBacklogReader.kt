package com.sleekydz86.idolglow.global.infrastructure.stream

import org.springframework.core.env.Environment
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.sql.ResultSet

@Component
class StreamBacklogReader(
    private val jdbcTemplate: JdbcTemplate,
    private val environment: Environment,
) {
    fun enabled(kind: StreamKind): Boolean = environment.getProperty(kind.enabledProperty, Boolean::class.java, false)

    fun counts(kind: StreamKind): StreamBacklogCounts {
        val unsent =
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) AS n, MIN(created_at) AS oldest FROM ${kind.outboxTable} WHERE sent_at IS NULL",
            ) { rs, _ -> rs.getLong("n") to rs.getTimestamp("oldest")?.toLocalDateTime() }
        val pending =
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ${kind.deadLetterTable} WHERE reprocessed_at IS NULL",
                Long::class.java,
            ) ?: 0L
        return StreamBacklogCounts(unsent?.first ?: 0L, unsent?.second, pending)
    }

    fun oldestUnsent(
        kind: StreamKind,
        limit: Int,
    ): List<StreamUnsentEvent> =
        jdbcTemplate.query(
            "SELECT id, event_id, ${kind.typeColumn} AS kind, ${kind.targetColumn} AS target, created_at " +
                "FROM ${kind.outboxTable} WHERE sent_at IS NULL ORDER BY id LIMIT ?",
            { rs, _ -> unsentEvent(rs) },
            limit,
        )

    fun backlog(kind: StreamKind): StreamBacklog {
        val counts = counts(kind)
        return StreamBacklog(
            stream = kind.tag,
            enabled = enabled(kind),
            unsent = counts.unsent,
            oldestUnsentAt = counts.oldestUnsentAt,
            pendingDeadLetters = counts.pendingDeadLetters,
            oldestUnsent = oldestUnsent(kind, OLDEST_LIMIT),
        )
    }

    private fun unsentEvent(rs: ResultSet): StreamUnsentEvent =
        StreamUnsentEvent(
            id = rs.getLong("id"),
            eventId = rs.getString("event_id"),
            type = rs.getString("kind"),
            target = rs.getString("target"),
            createdAt = rs.getTimestamp("created_at").toLocalDateTime(),
        )

    companion object {
        const val OLDEST_LIMIT: Int = 20
    }
}
