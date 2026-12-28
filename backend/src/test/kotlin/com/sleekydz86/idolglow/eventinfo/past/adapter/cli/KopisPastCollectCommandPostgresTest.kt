package com.sleekydz86.idolglow.eventinfo.past.adapter.cli

import com.sleekydz86.idolglow.eventinfo.past.infrastructure.KopisPastSourceAdapter
import com.sleekydz86.idolglow.eventinfo.past.infrastructure.KopisPastTestDatabase
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("KOPIS 지난 공연 실행 프로그램 처음부터 끝까지 (PostgreSQL)")
class KopisPastCollectCommandPostgresTest {
    private val dataSource = KopisPastTestDatabase.connect()
    private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val pages = mutableListOf<String>()
    private val startedAt = mutableListOf<Long>()
    private val lines = mutableListOf<String>()
    private var failing = true

    @BeforeEach
    fun setUp() {
        KopisPastTestDatabase.reset(dataSource)
        server.createContext("/") { exchange ->
            startedAt += System.nanoTime()
            val query =
                exchange.requestURI.query
                    .split("&")
                    .associate { it.substringBefore("=") to it.substringAfter("=") }
            val month = query.getValue("stdate").take(6)
            pages += "$month-${query["cpage"]}"
            val body = bodyOf(month).toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
        dataSource.destroy()
    }

    @DisplayName("준비, 시작, 실패로 멈춤, 이어 받기, 다시 이어 받기를 하고 인증키는 출력과 DB 에 남기지 않는다")
    @Test
    fun runsWholeFlow() {
        // given
        assertEquals(0, command().run(listOf("prepare")))

        // when
        val started = command().run(listOf("start"))
        val stopReason = queryText("select stop_reason from kopis_past_segment where stop_reason is not null")
        failing = false
        val resumed = command().run(listOf("resume"))
        val afterResume = pages.size to savedRows()
        val again = command().run(listOf("resume"))
        val afterAgain = pages.size to savedRows()
        val status = command().run(listOf("status"))

        // then
        assertEquals(listOf(1, 0, 0, 0), listOf(started, resumed, again, status))
        assertEquals(listOf("202401-1", "202402-1") + (2..12).map { "2024%02d-1".format(it) }, pages)
        assertTrue(startedAt.zipWithNext { before, after -> after - before }.all { it >= 2_000_000_000L })
        assertEquals(13, afterResume.second.size)
        assertEquals(afterResume, afterAgain)
        assertTrue(stopReason.contains("***"))
        assertEquals("저장된 공연=13 대조=맞음 오늘 호출=13", lines.last())
        assertEquals("합계 받은 줄=24 새로 저장=13 이미 있음=11 내용 바뀜=0 저장 못 함=0", lines[lines.size - 2])
        assertFalse((lines + stopReason).any { it.contains(KEY) || it.contains("secret%2Fkopis") })
    }

    @DisplayName("하루 상한을 3으로 정하면 세 번만 부르고 정상으로 멈춘다")
    @Test
    fun stopsAtConfiguredDailyLimit() {
        // given
        failing = false

        // when
        val exitCode = command(dailyLimit = "3").run(listOf("start"))

        // then
        assertEquals(0, exitCode)
        assertEquals(3, pages.size)
        assertTrue(lines.last().endsWith("오늘 호출=3"))
    }

    private fun command(dailyLimit: String = "300"): KopisPastCollectCommand {
        val connection = KopisPastTestDatabase.connection
        val env =
            mapOf(
                KopisPastSettings.DATABASE_URL to connection.url,
                KopisPastSettings.DATABASE_USER to connection.username,
                KopisPastSettings.DATABASE_PASSWORD to connection.password,
                KopisPastSettings.SERVICE_KEY to KEY,
                KopisPastSettings.DAILY_LIMIT to dailyLimit,
            )
        val properties = KopisApiProperties("http://127.0.0.1:${server.address.port}", KEY)
        return KopisPastCollectCommand(env, lines::add, KopisPastTestDatabase.NAME) {
            KopisPastSourceAdapter.create(properties, mask = it)
        }
    }

    private fun bodyOf(month: String): String {
        if (failing && month == "202402") {
            return "<dbs><db><returncode>02</returncode><errmsg>잘못된 키 $KEY</errmsg></db></dbs>"
        }
        return "<dbs>${performance("LONG")}${performance("PF$month")}</dbs>"
    }

    private fun performance(id: String): String =
        "<db><mt20id>$id</mt20id><prfnm>공연 $id</prfnm><prfpdfrom>2024.01.01</prfpdfrom>" +
            "<prfpdto>2024.12.31</prfpdto></db>"

    private fun savedRows(): List<String> =
        JdbcTemplate(dataSource).queryForList(
            "select kopis_id || content_hash || updated_at from kopis_past_performance order by kopis_id",
            String::class.java,
        )

    private fun queryText(sql: String): String =
        JdbcTemplate(dataSource).queryForObject(sql, String::class.java).orEmpty()

    companion object {
        private const val KEY: String = "secret/kopis+key"
    }
}
