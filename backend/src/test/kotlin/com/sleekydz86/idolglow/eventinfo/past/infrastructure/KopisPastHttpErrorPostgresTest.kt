package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunResult
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastCounts
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@DisplayName("KOPIS 지난 공연 받는 도중 400 응답 (PostgreSQL)")
class KopisPastHttpErrorPostgresTest {
    private val dataSource = KopisPastTestDatabase.connect()
    private val template = JdbcTemplate(dataSource)
    private val store = KopisPastJdbcStore(template, DataSourceTransactionManager(dataSource))
    private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val january = YearMonth.of(2024, 1)
    private val pages = mutableListOf<Int>()
    private var failing = true

    @BeforeEach
    fun setUp() {
        KopisPastTestDatabase.reset(dataSource)
        server.createContext("/") { exchange ->
            val page = Regex("cpage=(\\d+)").find(exchange.requestURI.query)!!.groupValues[1].toInt()
            pages += page
            val fails = failing && page == FAILED_PAGE
            val body = (if (fails) ERROR_BODY else bodyOf(page)).toByteArray()
            exchange.sendResponseHeaders(if (fails) 400 else 200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
        dataSource.destroy()
    }

    @DisplayName("3쪽에서 400 이 오면 앞의 200건만 남기고 멈추며 이어 받으면 누락과 중복 없이 250건이 된다")
    @Test
    fun keepsSavedPagesAndResumes() {
        // given
        val stopped = collect(KopisPastRunMode.START)
        val stoppedSegment = store.findSegments().single()
        val savedAtStop = savedIds()
        failing = false

        // when
        val resumed = collect(KopisPastRunMode.RESUME)

        // then
        val finished = store.findSegments().single()
        assertInstanceOf(KopisPastRunResult.Stopped::class.java, stopped)
        assertEquals(KopisPastSegmentStatus.STOPPED_BY_FAILURE, stoppedSegment.status)
        assertEquals(2, stoppedSegment.lastSavedPage)
        assertEquals(KopisPastCounts(received = 200, created = 200), stoppedSegment.counts)
        assertEquals((0 until 200).map(::idOf), savedAtStop)
        assertEquals(EXPECTED_REASON, stoppedSegment.stopReason)
        assertEquals(listOf("2026-12-28 12:00:00|2024-01|3|2|400|22|호출 제한 service=***|EXTRACTED|3"), failures())
        assertEquals(KopisPastRunResult.Completed, resumed)
        assertEquals(listOf(1, 2, 3, 3), pages)
        assertEquals(KopisPastCounts(received = 250, created = 250), finished.counts)
        assertEquals((0 until 250).map(::idOf), savedIds())
        assertEquals(4, store.usedCalls(LocalDate.of(2026, 12, 28)))
    }

    private fun collect(mode: KopisPastRunMode): KopisPastRunResult {
        var nanos = 0L
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { nanos += it.toNanos() })
        val properties = KopisApiProperties("http://127.0.0.1:${server.address.port}", KEY)
        val source = KopisPastSourceAdapter.create(properties) { it.replace(KEY, "***") }
        val clock = Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ZoneId.of("Asia/Seoul"))
        return KopisPastCollector(source, store, KopisPastRunLock(template), pacer, clock, dailyLimit = 300)
            .collect(listOf(january), mode)
    }

    @DisplayName("오류 기록 표에 쓰지 못해도 저장한 200건과 진행 위치가 남고 이어 받으면 250건이 된다")
    @Test
    fun resumesWhenFailureCannotBeRecorded() {
        // given
        template.execute("alter table kopis_past_failure rename to kopis_past_failure_hidden")
        try {
            collect(KopisPastRunMode.START)
        } finally {
            template.execute("alter table kopis_past_failure_hidden rename to kopis_past_failure")
        }
        val stopped = store.findSegments().single()
        failing = false

        // when
        val resumed = collect(KopisPastRunMode.RESUME)

        // then
        assertEquals(listOf(2, 200), listOf(stopped.lastSavedPage, stopped.counts.received))
        assertEquals("3쪽 실패. [오류 기록 실패 BadSqlGrammarException]", stopped.stopReason!!.substringBefore(" HTTP"))
        assertEquals(KopisPastRunResult.Completed, resumed)
        assertEquals((0 until 250).map(::idOf), savedIds())
    }

    private fun failures(): List<String> =
        template.queryForList(
            "select concat_ws('|', to_char(occurred_at at time zone 'Asia/Seoul', 'YYYY-MM-DD HH24:MI:SS'), " +
                "segment_month, page, last_saved_page, http_status, error_code, error_message, analysis, " +
                "total_calls) from kopis_past_failure order by id",
            String::class.java,
        )

    private fun savedIds(): List<String> =
        template.queryForList("select kopis_id from kopis_past_performance order by kopis_id", String::class.java)

    private fun bodyOf(page: Int): String {
        val from = (page - 1) * 100
        val rows = (from until minOf(from + 100, 250)).joinToString("") { rowOf(idOf(it)) }
        return "<dbs>$rows</dbs>"
    }

    private fun rowOf(id: String): String = "<db><mt20id>$id</mt20id><prfnm>공연 $id</prfnm></db>"

    private fun idOf(number: Int): String = "PF%03d".format(number)

    companion object {
        private const val KEY: String = "secret/kopis+key"
        private const val FAILED_PAGE: Int = 3
        private const val EXPECTED_REASON: String =
            "3쪽 실패. HTTP=400 KOPIS코드=22 호출 제한 service=***"
        private const val ERROR_BODY: String =
            "<dbs><db><returncode>22</returncode><errmsg>호출 제한 service=$KEY</errmsg></db></dbs>"
    }
}
