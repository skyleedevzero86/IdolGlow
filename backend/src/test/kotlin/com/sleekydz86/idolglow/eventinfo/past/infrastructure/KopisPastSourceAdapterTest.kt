package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis.EXTRACTED
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis.NO_RESPONSE
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis.UNREADABLE
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.time.Duration
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@DisplayName("KOPIS 지난 공연 응답 읽기")
class KopisPastSourceAdapterTest {
    private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val queries = mutableListOf<String>()

    @AfterEach
    fun stopServer() {
        server.stop(0)
    }

    @DisplayName("그 달 첫날부터 마지막 날까지 부르고 제목 없는 줄도 버리지 않는다")
    @Test
    fun keepsEveryRow() {
        // given
        val complete =
            "<db><mt20id>PF1</mt20id><prfnm>공연</prfnm><prfpdfrom>2024.02.01</prfpdfrom><prfpdto>2024.02.29</prfpdto>" +
                "<fcltynm>공연장</fcltynm><area>서울특별시</area><genrenm>연극</genrenm></db>"
        val source = sourceOf("<dbs>$complete<db><mt20id>PF2</mt20id></db></dbs>")

        // when
        val rows = source.read(YearMonth.of(2024, 2), page = 3)

        // then
        assertEquals(
            listOf(
                KopisPastRow("PF1", "공연", "공연장", "2024.02.01", "2024.02.29", "연극", "서울특별시"),
                KopisPastRow("PF2", null, null, null, null, null, null),
            ),
            rows,
        )
        assertEquals(
            setOf("stdate=20240201", "eddate=20240229", "cpage=3", "rows=100", "service=$KEY"),
            queries.single().split("&").toSet(),
        )
    }

    @DisplayName("자료 없음과 빈 목록은 0줄이다")
    @ParameterizedTest
    @ValueSource(strings = ["<dbs/>", "<dbs></dbs>", "<dbs><db><returncode>04</returncode></db></dbs>"])
    fun readsNoData(body: String) {
        // given
        val source = sourceOf(body)

        // when
        val rows = source.read(YearMonth.of(2024, 1), page = 1)

        // then
        assertEquals(emptyList<KopisPastRow>(), rows)
    }

    @DisplayName("200 으로 온 오류 코드는 0줄이 아니라 실패이고 코드와 가린 메시지를 알린다")
    @Test
    fun failsOnErrorCode() {
        // given
        val source = sourceOf("<dbs><db><returncode>02</returncode><errmsg>등록되지 않은 $KEY 키</errmsg></db></dbs>")

        // when
        val detail = failureOf(source)

        // then
        assertEquals(KopisPastErrorDetail(EXTRACTED, "등록되지 않은 *** 키", 200, "02"), detail)
    }

    @DisplayName("400·429·500·503 은 한 번만 부르고 오류 코드와 가린 메시지만 뽑는다")
    @ParameterizedTest
    @ValueSource(ints = [400, 429, 500, 503])
    fun extractsErrorOnHttpFailure(status: Int) {
        // given
        val error = "<returncode>22</returncode><errmsg>호출 제한 service=$KEY</errmsg><other>버릴 글</other>"
        val source = sourceOf("<dbs><db>$error</db></dbs>", status = status)

        // when
        val detail = failureOf(source)

        // then
        assertEquals(KopisPastErrorDetail(EXTRACTED, "호출 제한 service=***", status, "22"), detail)
    }

    @DisplayName("빈 응답과 깨진 XML 과 HTML 과 모르는 모양은 원문을 버리고 상태 번호와 분석 실패만 알린다")
    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "<dbs><db>",
            "<html><body>secret/kopis+key 점검 중</body></html>",
            "<!DOCTYPE dbs [<!ENTITY a \"b\">]><dbs><db><returncode>02</returncode></db></dbs>",
            "<dbs><db><returncode>secret/kopis+key</returncode><errmsg>글</errmsg></db></dbs>",
            "<dbs/>",
        ],
    )
    fun discardsUnreadableError(body: String) {
        // given
        val source = sourceOf(body, status = 400)

        // when
        val detail = failureOf(source)

        // then
        assertEquals(KopisPastErrorDetail(UNREADABLE, UNREADABLE_MESSAGE, 400), detail)
    }

    @DisplayName("200 이어도 목록이 아니면 0줄이 아니라 분석 실패다")
    @ParameterizedTest
    @ValueSource(strings = ["<html><body>점검 중</body></html>", "<dbs><db>", "<dbs>점검 중</dbs>", "<dbs><error/></dbs>"])
    fun failsWhenNotList(body: String) {
        // given
        val source = sourceOf(body)

        // when
        val detail = failureOf(source)

        // then
        assertEquals(KopisPastErrorDetail(UNREADABLE, UNREADABLE_MESSAGE, 200), detail)
    }

    @DisplayName("긴 오류 메시지는 500자까지만 남긴다")
    @Test
    fun limitsLongError() {
        // given
        val source = sourceOf(longError(5_000), status = 500)

        // when
        val detail = failureOf(source)

        // then
        assertEquals("가".repeat(500), detail.message)
    }

    @DisplayName("오류 본문이 너무 커서 읽지 못해도 상태 번호는 남는다")
    @Test
    fun keepsStatusWhenBodyTooLarge() {
        // given
        val source = sourceOf(longError(200_000), status = 503)

        // when
        val detail = failureOf(source)

        // then
        assertEquals(KopisPastErrorDetail(UNREADABLE, UNREADABLE_MESSAGE, 503), detail)
    }

    @DisplayName("응답이 시간 안에 오지 않으면 한 번만 부르고 인증키 없이 실패한다")
    @Test
    fun failsOnTimeout() {
        // given
        val source = sourceOf("<dbs/>", delay = Duration.ofSeconds(1), timeout = Duration.ofMillis(200))

        // when
        val detail = failureOf(source)

        // then
        assertEquals(CONNECTION_FAILURE, detail)
    }

    @DisplayName("KOPIS 가 답하지 않고 연결을 끊어도 몰래 다시 부르지 않는다")
    @Test
    fun doesNotRetryAfterReset() {
        // given
        val requests = AtomicInteger()
        val socket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { resetEveryRequest(socket, requests) }
        val source = KopisPastSourceAdapter.create(propertiesOf(socket.localPort), mask = ::maskKey)

        // when
        val error =
            socket.use {
                assertThrows<KopisPastReadException> { source.read(YearMonth.of(2024, 1), page = 1) }
            }

        // then
        assertEquals(CONNECTION_FAILURE, error.detail)
        assertEquals(1, requests.get())
    }

    private fun resetEveryRequest(
        socket: ServerSocket,
        requests: AtomicInteger,
    ) {
        while (!socket.isClosed) {
            val connection = runCatching { socket.accept() }.getOrNull() ?: return
            connection.use {
                it.getInputStream().read(ByteArray(4_096))
                requests.incrementAndGet()
                it.setSoLinger(true, 0)
            }
        }
    }

    private fun propertiesOf(port: Int): KopisApiProperties = KopisApiProperties("http://127.0.0.1:$port", KEY)

    private fun sourceOf(
        body: String,
        status: Int = 200,
        delay: Duration = Duration.ZERO,
        timeout: Duration = Duration.ofSeconds(10),
    ): KopisPastSourceAdapter {
        val bytes = body.toByteArray()
        server.createContext("/") { exchange ->
            queries += exchange.requestURI.query
            Thread.sleep(delay)
            exchange.responseHeaders.add("Content-Type", "application/xml; charset=UTF-8")
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) NO_BODY else bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return KopisPastSourceAdapter.create(propertiesOf(server.address.port), timeout, ::maskKey)
    }

    private fun failureOf(source: KopisPastSourceAdapter): KopisPastErrorDetail {
        val error = assertThrows<KopisPastReadException> { source.read(YearMonth.of(2024, 1), page = 1) }
        assertFalse(generateSequence<Throwable>(error) { it.cause }.any { it.toString().contains(KEY) })
        assertEquals(1, queries.size)
        return error.detail
    }

    private fun longError(length: Int): String =
        "<dbs><db><returncode>99</returncode><errmsg>${"가".repeat(length)}</errmsg></db></dbs>"

    private fun maskKey(text: String): String = text.replace(KEY, "***")

    companion object {
        private const val KEY: String = "secret/kopis+key"
        private const val NO_BODY: Long = -1
        private const val UNREADABLE_MESSAGE: String = "KOPIS 응답 내용을 분석하지 못했습니다."
        private val CONNECTION_FAILURE =
            KopisPastErrorDetail(NO_RESPONSE, "IllegalStateException KOPIS 연결 실패. path=pblprfr")
    }
}
