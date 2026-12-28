package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastStorePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisDailyUsage
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastCounts
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastFailure
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastPagePlan
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastPerformance
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.jdbc.core.namedparam.SqlParameterSource
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.time.LocalDate
import java.time.YearMonth

class KopisPastJdbcStore(
    private val jdbcTemplate: JdbcTemplate,
    transactionManager: PlatformTransactionManager,
) : KopisPastStorePort {
    private val transactionTemplate = TransactionTemplate(transactionManager)
    private val namedTemplate = NamedParameterJdbcTemplate(jdbcTemplate)

    override fun prepareSegments(months: List<YearMonth>): List<KopisPastSegment> {
        months.forEach { jdbcTemplate.update(INSERT_SEGMENT, it.toString(), KopisPastSegmentStatus.WAITING.name) }
        return findSegments().filter { it.month in months }
    }

    override fun findSegments(): List<KopisPastSegment> =
        jdbcTemplate.query(SELECT_SEGMENTS) { row, _ -> row.toSegment() }

    override fun saveState(segment: KopisPastSegment): KopisPastSegment = updateSegment(segment, segment.lastSavedPage)

    override fun savePage(
        segment: KopisPastSegment,
        rows: List<KopisPastRow>,
    ): KopisPastSegment =
        checkNotNull(
            transactionTemplate.execute {
                val plan = KopisPastPagePlan.of(rows, savedHashes(rows))
                saveAll(INSERT_PERFORMANCE, plan.inserts, segment.month)
                saveAll(UPDATE_PERFORMANCE, plan.updates, segment.month)
                updateSegment(segment.savePage(plan.counts), segment.lastSavedPage)
            },
        ) { "쪽 저장 결과가 없습니다. month=${segment.month} page=${segment.nextPage}" }

    override fun countCall(
        date: LocalDate,
        dailyLimit: Int,
    ): Boolean {
        val limit = KopisDailyUsage.requireLimit(dailyLimit)
        jdbcTemplate.update(INSERT_USAGE, date)
        return jdbcTemplate.update(COUNT_CALL, date, limit) == 1
    }

    override fun usedCalls(date: LocalDate): Int =
        jdbcTemplate.queryForList(SELECT_USAGE, Int::class.java, date).firstOrNull() ?: 0

    override fun countPerformances(): Int =
        jdbcTemplate.queryForObject("select count(*) from kopis_past_performance", Int::class.java) ?: 0

    override fun recordFailure(failure: KopisPastFailure) {
        jdbcTemplate.update(
            INSERT_FAILURE,
            Timestamp.from(failure.occurredAt),
            failure.month.toString(),
            failure.page,
            failure.lastSavedPage,
            failure.detail.httpStatus,
            failure.detail.errorCode,
            failure.detail.message,
            failure.detail.analysis.name,
        )
    }

    private fun savedHashes(rows: List<KopisPastRow>): Map<String, String> {
        val ids = rows.mapNotNull { it.toPerformance()?.kopisId }.distinct()
        if (ids.isEmpty()) return emptyMap()
        return namedTemplate
            .query(SELECT_HASHES, MapSqlParameterSource("ids", ids)) { row, _ ->
                row.getString("kopis_id") to row.getString("content_hash")
            }.toMap()
    }

    private fun saveAll(
        sql: String,
        items: List<KopisPastPerformance>,
        month: YearMonth,
    ) {
        if (items.isEmpty()) return
        val parameters = items.map { it.toParameters(month) }.toTypedArray<SqlParameterSource>()
        namedTemplate.batchUpdate(sql, parameters)
    }

    private fun updateSegment(
        segment: KopisPastSegment,
        expectedLastPage: Int,
    ): KopisPastSegment {
        val counts = segment.counts
        val updated =
            jdbcTemplate.update(
                UPDATE_SEGMENT,
                segment.status.name,
                segment.lastSavedPage,
                counts.received,
                counts.created,
                counts.existing,
                counts.changed,
                counts.rejected,
                segment.stopReason,
                segment.month.toString(),
                expectedLastPage,
            )
        check(updated == 1) { "구간의 진행 위치가 달라 저장하지 않았습니다. month=${segment.month} page=$expectedLastPage" }
        return segment
    }

    companion object {
        private const val INSERT_SEGMENT =
            "insert into kopis_past_segment (segment_month, status) values (?, ?) " +
                "on conflict (segment_month) do nothing"
        private const val SELECT_SEGMENTS = "select * from kopis_past_segment order by segment_month"
        private const val UPDATE_SEGMENT =
            "update kopis_past_segment set status = ?, last_saved_page = ?, received_count = ?, created_count = ?, " +
                "existing_count = ?, changed_count = ?, rejected_count = ?, stop_reason = ?, " +
                "updated_at = current_timestamp " +
                "where segment_month = ? and last_saved_page = ? and status <> 'COMPLETED'"
        private const val INSERT_USAGE =
            "insert into kopis_past_daily_usage (usage_date, call_count) values (?, 0) " +
                "on conflict (usage_date) do nothing"
        private const val COUNT_CALL =
            "update kopis_past_daily_usage set call_count = call_count + 1 where usage_date = ? and call_count < ?"
        private const val SELECT_USAGE = "select call_count from kopis_past_daily_usage where usage_date = ?"
        private const val INSERT_FAILURE =
            "insert into kopis_past_failure (occurred_at, segment_month, page, last_saved_page, http_status, " +
                "error_code, error_message, analysis, total_calls) values (?, ?, ?, ?, ?, ?, ?, ?, " +
                "(select coalesce(sum(call_count), 0) from kopis_past_daily_usage))"
        private const val SELECT_HASHES =
            "select kopis_id, content_hash from kopis_past_performance where kopis_id in (:ids)"
        private const val INSERT_PERFORMANCE =
            "insert into kopis_past_performance (kopis_id, title, venue, start_date, end_date, genre, area, " +
                "content_hash, first_segment_month) values (:kopisId, :title, :venue, :startDate, :endDate, " +
                ":genre, :area, :contentHash, :month)"
        private const val UPDATE_PERFORMANCE =
            "update kopis_past_performance set title = :title, venue = :venue, start_date = :startDate, " +
                "end_date = :endDate, genre = :genre, area = :area, content_hash = :contentHash, " +
                "updated_at = current_timestamp where kopis_id = :kopisId"
    }
}

private fun ResultSet.toSegment(): KopisPastSegment =
    KopisPastSegment(
        month = YearMonth.parse(getString("segment_month")),
        status = KopisPastSegmentStatus.valueOf(getString("status")),
        lastSavedPage = getInt("last_saved_page"),
        counts =
            KopisPastCounts(
                received = getInt("received_count"),
                created = getInt("created_count"),
                existing = getInt("existing_count"),
                changed = getInt("changed_count"),
                rejected = getInt("rejected_count"),
            ),
        stopReason = getString("stop_reason"),
    )

private fun KopisPastPerformance.toParameters(month: YearMonth): MapSqlParameterSource =
    MapSqlParameterSource()
        .addValue("kopisId", kopisId)
        .addValue("title", title)
        .addValue("venue", venue, Types.VARCHAR)
        .addValue("startDate", startDate, Types.DATE)
        .addValue("endDate", endDate, Types.DATE)
        .addValue("genre", genre, Types.VARCHAR)
        .addValue("area", area, Types.VARCHAR)
        .addValue("contentHash", contentHash)
        .addValue("month", month.toString())
