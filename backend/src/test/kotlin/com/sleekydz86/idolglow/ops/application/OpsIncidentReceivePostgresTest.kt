package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveService
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("Grafana 경보 수신 중복 막기")
class OpsIncidentReceivePostgresTest : OpsIncidentPostgresSupport() {
    @Autowired private lateinit var receiveService: OpsIncidentReceiveService

    @DisplayName("같은 경보가 다시 오면 장애 기록은 하나이고 받은 횟수만 늘며 분석은 한 번만 띄운다")
    @Test
    fun duplicateAlertKeepsOneIncident() {
        // given
        val fingerprint = UUID.randomUUID().toString().take(16)
        val body = body(fingerprint, "firing")

        // when
        receiveService.receive(body)
        receiveService.receive(body)

        // then
        assertEquals(1, count("select count(*) from ops_incident where fingerprint = ?", fingerprint))
        assertEquals(2, count("select receive_count from ops_incident where fingerprint = ?", fingerprint))
        verify(exactly = 1) { analysisLauncher.launch(any()) }
    }

    @DisplayName("같은 경보를 8곳에서 동시에 받아도 장애 기록은 하나다")
    @Test
    fun concurrentAlertKeepsOneIncident() {
        // given
        val fingerprint = UUID.randomUUID().toString().take(16)
        val body = body(fingerprint, "firing")
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)

        // when
        val futures = (1..THREADS).map { pool.submit<Unit> { start.await(); receiveService.receive(body) } }
        start.countDown()
        futures.forEach { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(1, count("select count(*) from ops_incident where fingerprint = ?", fingerprint))
        assertEquals(THREADS, count("select receive_count from ops_incident where fingerprint = ?", fingerprint))
    }

    @DisplayName("해제 경보는 해제 시각만 남기고 장애 기록 상태는 바꾸지 않는다")
    @Test
    fun resolvedAlertKeepsStatus() {
        // given
        val fingerprint = UUID.randomUUID().toString().take(16)
        receiveService.receive(body(fingerprint, "firing"))

        // when
        receiveService.receive(body(fingerprint, "resolved"))

        // then
        assertEquals("OPEN", text("select status from ops_incident where fingerprint = ?", fingerprint))
        val sql = "select count(*) from ops_incident where fingerprint = ? and alert_resolved_at is not null"
        val resolved = count(sql, fingerprint)
        assertEquals(1, resolved)
    }

    private fun body(
        fingerprint: String,
        state: String,
    ): ByteArray =
        (
            """{"status":"$state","alerts":[{"status":"$state","fingerprint":"$fingerprint",""" +
                """"startsAt":"2026-12-22T04:17:20Z",""" +
                """"endsAt":"2026-12-22T05:00:00Z","labels":{"alertname":"경보","project":"idolglow",""" +
                """"rule_uid":"idolglow-dead-letter-pending"}}]}"""
        ).toByteArray()

    companion object {
        private const val THREADS = 8
    }
}
