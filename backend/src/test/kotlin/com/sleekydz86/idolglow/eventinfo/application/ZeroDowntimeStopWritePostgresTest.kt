package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventCollectStatus
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("무중단 전환 5단계 앞부분: 서버가 옛 수집 시각 칸에 쓰지 않기")
class ZeroDowntimeStopWritePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var eventMetaTxService: EventMetaTxService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from event_collect_log where source = ?", SOURCE)
    }

    @DisplayName("서버 엔티티는 옛 칸 collected_at을 더는 알지 못한다")
    @Test
    fun entityNoLongerMapsOldColumn() {
        // given
        val sql =
            "select count(*) from information_schema.columns " +
                "where table_schema = current_schema() and table_name = 'event_collect_log' and column_name = ?"

        // when
        val oldColumns = jdbcTemplate.queryForObject(sql, Long::class.java, "collected_at")
        val newColumns = jdbcTemplate.queryForObject(sql, Long::class.java, "collected_at_tz")

        // then
        assertEquals(0L, oldColumns)
        assertEquals(1L, newColumns)
    }

    @DisplayName("실제 수집 흐름으로 저장한 기록은 새 칸에 방금 시각이 들어간다")
    @Test
    fun collectFlowWritesNewColumn() {
        // given
        val source = SOURCE

        // when
        eventMetaTxService.recordRun(source, EventCollectStatus.SUCCESS, 5, null)

        // then
        val secondsAgo =
            jdbcTemplate.queryForObject(
                "select extract(epoch from (now() - collected_at_tz)) from event_collect_log where source = ?",
                Double::class.java,
                source,
            )!!
        assertTrue(secondsAgo in 0.0..MAX_SECONDS_AGO, "secondsAgo=$secondsAgo")
    }

    companion object {
        private const val SOURCE: String = "STOP_WRITE_FLOW"
        private const val MAX_SECONDS_AGO: Double = 60.0
    }
}
