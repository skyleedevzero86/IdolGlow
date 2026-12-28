package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.pastRow
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastSourcePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastCounts
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager

@DisplayName("KOPIS 지난 공연 저장 (PostgreSQL)")
class KopisPastJdbcStorePostgresTest {
    private val dataSource = KopisPastTestDatabase.connect()
    private val jdbcTemplate = JdbcTemplate(dataSource)
    private val store = KopisPastJdbcStore(jdbcTemplate, DataSourceTransactionManager(dataSource))
    private val months = listOf(YearMonth.of(2024, 1), YearMonth.of(2024, 2))
    private val fullPage = (1..100).map { pastRow("PF$it") }

    @BeforeEach
    fun setUp() {
        KopisPastTestDatabase.reset(dataSource)
    }

    @AfterEach
    fun tearDown() {
        dataSource.destroy()
    }

    @DisplayName("쪽을 저장하면 공연과 건수와 진행 쪽이 함께 남고 다시 준비해도 지워지지 않는다")
    @Test
    fun savesPageWithProgress() {
        // given
        val running = startedJanuary()

        // when
        store.savePage(running, fullPage)
        val segments = store.prepareSegments(months)

        // then
        assertEquals(100, store.countPerformances())
        assertEquals(1, segments.first().lastSavedPage)
        assertEquals(KopisPastSegmentStatus.RUNNING, segments.first().status)
        assertEquals(KopisPastCounts(received = 100, created = 100), segments.first().counts)
        assertEquals(KopisPastSegment(months.last()), segments.last())
    }

    @DisplayName("쪽 저장이 중간에 실패하면 공연과 건수와 진행 쪽이 모두 저장 전 그대로다")
    @Test
    fun rollsBackWholePage() {
        // given
        val afterFirstPage = store.savePage(startedJanuary(), fullPage)
        val rows = listOf(pastRow("PF101"), pastRow("PF1", title = "가".repeat(256)))

        // when
        assertThrows<DataAccessException> { store.savePage(afterFirstPage, rows) }

        // then
        assertEquals(100, store.countPerformances())
        assertEquals(afterFirstPage, store.findSegments().first())
    }

    @DisplayName("저장이 실패하면 DB 가 알린 원인을 남기고 공연 제목은 남기지 않는다")
    @Test
    fun recordsSaveCause() {
        // given
        var nanos = 0L
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { nanos += it.toNanos() })
        val source =
            object : KopisPastSourcePort {
                override fun read(
                    month: YearMonth,
                    page: Int,
                ) = listOf(pastRow("PF1"), pastRow("PF2", title = "가".repeat(256)))
            }
        val lock = KopisPastRunLock(jdbcTemplate)
        val collector = KopisPastCollector(source, store, lock, pacer, Clock.systemDefaultZone(), dailyLimit = 300)

        // when
        collector.collect(months, KopisPastRunMode.START)

        // then
        val message = jdbcTemplate.queryForObject("select error_message from kopis_past_failure", String::class.java)!!
        assertTrue(message.startsWith("저장 실패 DataIntegrityViolationException: "))
        assertTrue(message.endsWith("ERROR: value too long for type character varying(255)"))
        assertFalse(message.contains("가가"))
        assertEquals("1쪽 실패. $message", store.findSegments().first().stopReason)
        assertEquals(0, store.countPerformances())
    }

    @DisplayName("진행 위치가 이미 바뀐 구간에는 저장하지 않고 넣던 공연도 취소한다")
    @Test
    fun rejectsStaleProgress() {
        // given
        val running = startedJanuary()
        store.savePage(running, fullPage)

        // when
        assertThrows<IllegalStateException> { store.savePage(running, listOf(pastRow("PF999"))) }

        // then
        assertEquals(100, store.countPerformances())
        assertEquals(1, store.findSegments().first().lastSavedPage)
    }

    @DisplayName("다음 달에 다시 온 공연은 한 번만 남고 바뀐 내용으로 고친다")
    @Test
    fun keepsOneRowAcrossMonths() {
        // given
        store.savePage(startedJanuary(), listOf(pastRow("PF1"), pastRow("PF2", title = "처음 제목")))
        val february = store.saveState(store.findSegments().last().start(store.findSegments().first()))

        // when
        val saved = store.savePage(february, listOf(pastRow("PF1"), pastRow("PF2", title = "바뀐 제목")))

        // then
        val titles = "select title from kopis_past_performance order by kopis_id"
        assertEquals(KopisPastCounts(received = 2, existing = 2, changed = 1), saved.counts)
        assertEquals(listOf("공연 PF1", "바뀐 제목"), jdbcTemplate.queryForList(titles, String::class.java))
    }

    @DisplayName("같은 자료 100건이 그대로 다시 들어오면 새로 저장하지 않고 이미 있음으로 센다")
    @Test
    fun savesNothingWhenSameRowsReturn() {
        // given
        store.savePage(startedJanuary(), fullPage).let { store.savePage(it, emptyList()) }
        val rowsQuery = "select kopis_id || content_hash || updated_at from kopis_past_performance order by kopis_id"
        val before = jdbcTemplate.queryForList(rowsQuery, String::class.java)
        val february = store.saveState(store.findSegments().last().start(store.findSegments().first()))

        // when
        val saved = store.savePage(february, fullPage)

        // then
        assertEquals(KopisPastCounts(received = 100, existing = 100), saved.counts)
        assertEquals(100, before.size)
        assertEquals(before, jdbcTemplate.queryForList(rowsQuery, String::class.java))
    }

    @DisplayName("한글·일본어·중국어·이모지 255자 제목과 빈 날짜를 그대로 저장하고 읽는다")
    @Test
    fun keepsMultilingualTitle() {
        // given
        val title = "가あ中😀".repeat(63) + "끝글자"
        val row = pastRow("PF1", title).copy(venue = null, startDate = "미정", endDate = null, genre = null, area = null)

        // when
        store.savePage(startedJanuary(), listOf(row))

        // then
        val saved = jdbcTemplate.queryForMap("select * from kopis_past_performance")
        assertEquals(255, title.codePointCount(0, title.length))
        assertEquals(title, saved["title"])
        assertEquals(setOf(null), listOf("venue", "start_date", "end_date", "genre", "area").map { saved[it] }.toSet())
    }

    @DisplayName("300번까지만 세고 다른 연결로 다시 켜도 이어서 센다")
    @Test
    fun countsCallsAcrossRestart() {
        // given
        val date = LocalDate.of(2026, 12, 28)
        jdbcTemplate.update("insert into kopis_past_daily_usage (usage_date, call_count) values (?, 298)", date)
        val restarted = KopisPastTestDatabase.connect()

        // when
        val first = store.countCall(date, 300)
        val others =
            try {
                val other = KopisPastJdbcStore(JdbcTemplate(restarted), DataSourceTransactionManager(restarted))
                listOf(other.countCall(date, 300), other.countCall(date, 300))
            } finally {
                restarted.destroy()
            }

        // then
        assertEquals(listOf(true, true, false), listOf(first) + others)
        assertEquals(300, store.usedCalls(date))
        assertEquals(0, store.usedCalls(date.plusDays(1)))
    }

    private fun startedJanuary(): KopisPastSegment =
        store.saveState(store.prepareSegments(months).first().start(null))
}
