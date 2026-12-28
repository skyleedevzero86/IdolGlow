package com.sleekydz86.idolglow.eventinfo.past.adapter.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException

@DisplayName("KOPIS 지난 공연 실행 프로그램")
class KopisPastCollectMainTest {
    private val env =
        mapOf(
            KopisPastSettings.DATABASE_URL to "jdbc:postgresql://localhost:5433/idolglow_kopis_past",
            KopisPastSettings.DATABASE_USER to "tester",
            KopisPastSettings.DATABASE_PASSWORD to "db-secret",
            KopisPastSettings.SERVICE_KEY to "secret/kopis+key",
        )

    @DisplayName("서비스 DB 나 다른 서버 주소로는 시작하지 않는다")
    @ParameterizedTest
    @ValueSource(
        strings = [
            "jdbc:postgresql://localhost:5433/idolglow",
            "jdbc:postgresql://localhost:5433/idolglow_test",
            "jdbc:postgresql://localhost:5433/idolglow_t35_test",
            "jdbc:postgresql://localhost:5433/idolglow_kopis_past2",
            "jdbc:postgresql://db.example.com:5433/idolglow_kopis_past",
            "jdbc:postgresql://localhost:5433/idolglow_kopis_past?currentSchema=public",
            "jdbc:mysql://localhost:3306/idolglow_kopis_past",
        ],
    )
    fun refusesOtherDatabase(url: String) {
        // given
        val lines = mutableListOf<String>()
        val command = KopisPastCollectCommand(env + (KopisPastSettings.DATABASE_URL to url), lines::add)

        // when
        val exitCode = command.run(listOf("status"))

        // then
        assertEquals(1, exitCode)
        assertTrue(lines.single().contains("다른 DB 에는 저장하지 않습니다"))
    }

    @DisplayName("허용하지 않은 DB 면 DB 에 접속하지도 KOPIS 를 준비하지도 않는다")
    @ParameterizedTest
    @ValueSource(strings = ["prepare", "start", "resume", "status"])
    fun stopsBeforeConnecting(name: String) {
        // given
        val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 300 }
        val url = "jdbc:postgresql://127.0.0.1:${socket.localPort}/idolglow_test"
        val blocked = env + (KopisPastSettings.DATABASE_URL to url)
        var sources = 0
        val command =
            KopisPastCollectCommand(blocked, {}) {
                sources += 1
                error("KOPIS 를 준비하면 안 됩니다.")
            }

        // when
        val exitCode = command.run(listOf(name))

        // then
        assertEquals(listOf(1, 0), listOf(exitCode, sources))
        socket.use { assertThrows<SocketTimeoutException> { it.accept() } }
    }

    @DisplayName("모르는 명령이거나 명령이 하나가 아니면 시작하지 않는다")
    @Test
    fun refusesUnknownCommand() {
        // given
        val lines = mutableListOf<String>()
        val command = KopisPastCollectCommand(env, lines::add)

        // when
        val exitCodes = listOf(listOf("restart"), emptyList(), listOf("start", "resume")).map(command::run)

        // then
        assertEquals(listOf(1, 1, 1), exitCodes)
        assertTrue(lines.all { it.contains("prepare, start, resume, status") })
    }

    @DisplayName("하루 상한은 비우면 300이고 숫자가 아니거나 300을 넘으면 거절한다")
    @Test
    fun readsDailyLimit() {
        // given
        val name = KopisPastSettings.DAILY_LIMIT

        // when
        val limits = listOf(env, env + (name to "3")).map { KopisPastSettings.from(it).dailyLimit }

        // then
        assertEquals(listOf(300, 3), limits)
        listOf("301", "0", "많이").forEach { value ->
            assertThrows<IllegalArgumentException> { KopisPastSettings.from(env + (name to value)) }
        }
    }

    @DisplayName("출력할 글에서 인증키와 주소용으로 바뀐 인증키와 DB 비밀번호를 가린다")
    @Test
    fun masksSecrets() {
        // given
        val text = "secret/kopis+key service=secret%2Fkopis%2Bkey password=db-secret"

        // when
        val masked = KopisPastSettings.mask(env, text)

        // then
        assertFalse(listOf("kopis+key", "kopis%2Bkey", "db-secret").any(masked::contains))
    }
}
