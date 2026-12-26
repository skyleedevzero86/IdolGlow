package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.llm.LlmResult
import com.sleekydz86.idolglow.ops.application.FakeAiCall.Companion.held
import com.sleekydz86.idolglow.ops.application.FakeAiCall.Companion.ready
import com.sleekydz86.idolglow.ops.application.FakeAiCall.Companion.stopped
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentAnalysisLauncher
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveService
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.recovery.OpsRecoveryRunner
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@DisplayName("같은 장애를 겹쳐 분석하지 않기")
class OpsIncidentAnalysisOverlapPostgresTest : OpsIncidentPostgresSupport() {
    @Autowired private lateinit var opsIncidentPort: OpsIncidentPort

    @Autowired private lateinit var receiveService: OpsIncidentReceiveService

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    @Qualifier("opsLlmCallExecutor")
    private lateinit var llmCallExecutor: ThreadPoolTaskExecutor

    private val servers = Executors.newFixedThreadPool(SERVERS)
    private val serverClockMinutes = ThreadLocal.withInitial { 0L }
    private val aiCalls = AtomicInteger()
    private var script: List<FakeAiCall> = emptyList()
    private val launcher by lazy { OpsIncidentAnalysisLauncher(proposalService) }
    private val runner by lazy { OpsRecoveryRunner(mockk(relaxed = true), reopener, opsIncidentPort, launcher) }

    @BeforeEach
    fun separateServers() {
        jdbcTemplate.update("update ops_incident set analyzed_at = localtimestamp(6) where status = 'OPEN'")
        llmCallExecutor.corePoolSize = SERVERS
        every { dependencyProbe.searchEngineReady() } returns false
        every { analysisLauncher.launch(any()) } answers { launcher.analyzeNow(firstArg()) }
        mockkStatic(LocalDateTime::class)
        every { LocalDateTime.now() } answers { callOriginal().plusMinutes(serverClockMinutes.get()) }
    }

    @AfterEach
    fun stopServers() {
        unmockkStatic(LocalDateTime::class)
        script.forEach(FakeAiCall::release)
        servers.shutdownNow()
        llmCallExecutor.corePoolSize = 1
    }

    @DisplayName("첫 분석이 AI 답을 기다릴 때 10초 주기 점검이 돌아도 호출·근거·승인 요청은 하나씩이다")
    @Test
    fun tickSkipsRunningAnalysis() {
        // given
        val (first) = fakeAi(held(proposal()), ready(proposal()))
        val incidentId = incident()
        val analysis = server { launcher.analyzeNow(incidentId) }
        first.awaitStarted()

        // when
        runner.tick()
        first.release()
        analysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertEquals(Outcome(aiCalls = 1, evidences = 1, requests = 1, status = "PROPOSED"), outcomeOf(incidentId))
    }

    @DisplayName("두 서버가 같은 장애를 동시에 잡아도 한쪽만 근거를 남기고 AI 를 부른다")
    @Test
    fun onlyOneServerTakesIncident() {
        // given
        val (first) = fakeAi(held(proposal()), ready(proposal()))
        val incidentId = incident()
        meetWhileCollecting()

        // when
        val analyses = (1..SERVERS).map { server { launcher.analyzeNow(incidentId) } }
        first.awaitStarted()
        CompletableFuture.anyOf(*analyses.toTypedArray()).get(WAIT_SECONDS, TimeUnit.SECONDS)
        val evidence = evidenceOf(incidentId)
        first.release()
        analyses.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }

        // then
        assertAll(
            { assertEquals(Outcome(1, 1, 1, "PROPOSED"), outcomeOf(incidentId)) },
            { assertEquals(evidence, evidenceOf(incidentId)) },
        )
    }

    @DisplayName("다른 서버가 분석 시작을 저장하는 중이면 그 저장을 기다렸다가 AI 를 부르지 않고 물러난다")
    @Test
    fun waitsForOtherServerStart() {
        // given
        fakeAi(ready(proposal()))
        val incidentId = incident()
        lateinit var analysis: CompletableFuture<Void>

        // when
        TransactionTemplate(transactionManager).executeWithoutResult {
            otherServerStarted(incidentId, "0 seconds")
            analysis = server { launcher.analyzeNow(incidentId) }
            awaitLockWaiter()
        }
        analysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertEquals(Outcome(aiCalls = 0, evidences = 0, requests = 0, status = "OPEN"), outcomeOf(incidentId))
    }

    @DisplayName("AI 실패 10분 뒤 같은 경보 두 건이 동시에 와도 다시 분석은 한 번이다")
    @Test
    fun simultaneousRepeatAlertsReanalyzeOnce() {
        // given
        val (_, retry) = fakeAi(ready(null), held(proposal()), ready(proposal()))
        val fingerprint = fingerprint()
        val incidentId = incident(fingerprint)
        launcher.analyzeNow(incidentId)
        rewind(incidentId, "10 minutes")
        meetWhileCollecting()

        // when
        val alerts = (1..SERVERS).map { server { repeatAlert(fingerprint) } }
        retry.awaitStarted()
        CompletableFuture.anyOf(*alerts.toTypedArray()).get(WAIT_SECONDS, TimeUnit.SECONDS)
        retry.release()
        alerts.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }

        // then
        assertEquals(Outcome(aiCalls = 2, evidences = 2, requests = 1, status = "PROPOSED"), outcomeOf(incidentId))
    }

    @DisplayName("결론 없이 끊긴 분석은 DB 시각으로 2분 전에는 그대로 두고, 2분이 지나면 점검이 다시 분석한다")
    @ParameterizedTest(name = "점검하는 서버 시계 {0}분")
    @ValueSource(longs = [0, 3, -3])
    fun tickRetriesAbandonedAnalysis(clock: Long) {
        // given
        fakeAi(ready(proposal()))
        val incidentId = incident()

        // when
        otherServerStarted(incidentId, "110 seconds")
        server(clock) { runner.tick() }.get(WAIT_SECONDS, TimeUnit.SECONDS)
        val before = outcomeOf(incidentId)
        otherServerStarted(incidentId, "2 minutes")
        server(clock) { runner.tick() }.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertAll(
            { assertEquals(Outcome(0, 0, 0, "OPEN"), before) },
            { assertEquals(Outcome(1, 1, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    @DisplayName("서버 종료로 분석 스레드가 끊기면 AI 실패로 적지 않고, 2분 뒤 점검이 다시 분석한다")
    @Test
    fun interruptedAnalysisIsRetried() {
        // given
        val (first) = fakeAi(held(proposal()), ready(proposal()))
        val incidentId = incident()
        val analysis = thread { launcher.analyzeNow(incidentId) }
        first.awaitStarted()

        // when
        analysis.interrupt()
        analysis.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS))
        val failures = events(incidentId, "NO_PROPOSAL")
        rewind(incidentId, "2 minutes")
        runner.tick()

        // then
        assertAll(
            { assertEquals(0, failures) },
            { assertEquals(Outcome(2, 2, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    @DisplayName("AI 실패 뒤 다시 분석하다 서버가 꺼져도 실패를 더 적지 않고, 2분 뒤 점검이 이어서 분석한다")
    @Test
    fun interruptedReanalysisIsRetried() {
        // given
        val (_, retry) = fakeAi(ready(null), held(proposal()), ready(proposal()))
        val fingerprint = fingerprint()
        val incidentId = incident(fingerprint)
        launcher.analyzeNow(incidentId)
        rewind(incidentId, "10 minutes")
        val reanalysis = thread { repeatAlert(fingerprint) }
        retry.awaitStarted()

        // when
        reanalysis.interrupt()
        reanalysis.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS))
        val failures = events(incidentId, "NO_PROPOSAL")
        rewind(incidentId, "110 seconds")
        runner.tick()
        val before = outcomeOf(incidentId)
        rewind(incidentId, "10 seconds")
        runner.tick()

        // then
        assertAll(
            { assertEquals(1, failures) },
            { assertEquals(Outcome(2, 2, 0, "OPEN"), before) },
            { assertEquals(Outcome(3, 3, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    @DisplayName("서버 종료로 AI 호출 스레드가 먼저 끊겨도 AI 실패로 적지 않고, 2분 뒤 점검이 다시 분석한다")
    @Test
    fun interruptedAiCallIsRetried() {
        // given
        fakeAi(stopped(), ready(proposal()))
        val incidentId = incident()

        // when
        launcher.analyzeNow(incidentId)
        val failures = events(incidentId, "NO_PROPOSAL")
        rewind(incidentId, "2 minutes")
        runner.tick()

        // then
        assertAll(
            { assertEquals(0, failures) },
            { assertEquals(Outcome(2, 2, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    @DisplayName("AI 가 실패하면 점검은 다시 부르지 않고, DB 시각으로 10분 뒤 같은 경보가 와야 한 번 더 분석한다")
    @ParameterizedTest(name = "실패한 서버 시계 {0}분, 경보 받은 서버 시계 {1}분")
    @CsvSource("0, 0", "-3, 3", "3, -3")
    fun aiFailureKeepsTenMinuteRule(
        failedClock: Long,
        alertClock: Long,
    ) {
        // given
        fakeAi(ready(null), ready(proposal()))
        val fingerprint = fingerprint()
        val incidentId = incident(fingerprint)
        server(failedClock) { launcher.analyzeNow(incidentId) }.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // when
        rewind(incidentId, "590 seconds")
        server(alertClock) { repeatAlert(fingerprint) }.get(WAIT_SECONDS, TimeUnit.SECONDS)
        val before = outcomeOf(incidentId)
        rewind(incidentId, "10 seconds")
        server(alertClock) { runner.tick() }.get(WAIT_SECONDS, TimeUnit.SECONDS)
        val afterTick = outcomeOf(incidentId)
        server(alertClock) { repeatAlert(fingerprint) }.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertAll(
            { assertEquals(Outcome(1, 1, 0, "OPEN"), before) },
            { assertEquals(Outcome(1, 1, 0, "OPEN"), afterTick) },
            { assertEquals(Outcome(2, 2, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    @DisplayName("2분을 넘겨 늦게 온 첫 분석의 답이나 실패는 새 분석의 근거·결과를 바꾸지 않고 승인 요청도 늘리지 않는다")
    @ParameterizedTest(name = "늦은 결과 {0}, 첫 서버 시계 {1}분, 새 서버 시계 {2}분")
    @CsvSource("ANSWER, 0, 0", "FAILURE, 0, 0", "ANSWER, 3, -3", "FAILURE, -3, 3")
    fun lateFirstResultIsDropped(
        late: LateResult,
        firstClock: Long,
        newClock: Long,
    ) {
        // given
        val newId = deadLetter()
        val lateAnswer = if (late == LateResult.ANSWER) proposal("늦게 온 첫 분석의 답") else null
        val (first, second) = fakeAi(held(lateAnswer), held(proposal("새 분석의 답", newId)))
        val incidentId = incident()
        val firstAnalysis = server(firstClock) { launcher.analyzeNow(incidentId) }
        first.awaitStarted()
        rewind(incidentId, "2 minutes")
        val newAnalysis = server(newClock) { runner.tick() }
        second.awaitStarted()
        val evidence = evidenceOf(incidentId)

        // when
        first.release()
        firstAnalysis.get(WAIT_SECONDS, TimeUnit.SECONDS)
        val afterLate = outcomeOf(incidentId)
        val lateFailures = events(incidentId, "NO_PROPOSAL")
        second.release()
        newAnalysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertAll(
            { assertEquals(Outcome(2, 2, 0, "OPEN"), afterLate) },
            { assertEquals(0, lateFailures) },
            { assertEquals(evidence, evidenceOf(incidentId)) },
            { assertEquals(Outcome(2, 2, 1, "PROPOSED"), outcomeOf(incidentId)) },
            { assertEquals("새 분석의 답 / $newId", resultOf(incidentId)) },
        )
    }

    @DisplayName("새 분석이 AI 실패로 끝난 뒤 늦게 온 첫 분석의 답도 승인 요청을 만들지 않는다")
    @Test
    fun lateAnswerAfterFailedRetryIsDropped() {
        // given
        val (first) = fakeAi(held(proposal()), ready(null))
        val incidentId = incident()
        val firstAnalysis = server { launcher.analyzeNow(incidentId) }
        first.awaitStarted()
        rewind(incidentId, "2 minutes")
        runner.tick()

        // when
        first.release()
        firstAnalysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertAll(
            { assertEquals(Outcome(2, 2, 0, "OPEN"), outcomeOf(incidentId)) },
            { assertEquals(1, events(incidentId, "NO_PROPOSAL")) },
        )
    }

    @DisplayName("새 분석의 시작이 저장되는 순간에 늦은 답이 와도 그 저장을 기다렸다가 버린다")
    @Test
    fun lateAnswerWaitsForNewStart() {
        // given
        val (first) = fakeAi(held(proposal()))
        val incidentId = incident()
        val firstAnalysis = server { launcher.analyzeNow(incidentId) }
        first.awaitStarted()

        // when
        TransactionTemplate(transactionManager).executeWithoutResult {
            otherServerStarted(incidentId, "0 seconds")
            first.release()
            awaitLockWaiter()
        }
        firstAnalysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertEquals(Outcome(aiCalls = 1, evidences = 1, requests = 0, status = "OPEN"), outcomeOf(incidentId))
    }

    @DisplayName("서버 시계가 3분 어긋나도 분석 시작은 DB 시각으로 남고 다른 서버가 다시 분석하지 않는다")
    @ParameterizedTest(name = "첫 서버 시계 {0}분, 다른 서버 시계 {1}분")
    @CsvSource("0, 3", "-3, 0", "-3, 3", "3, -3")
    fun skewedClockDoesNotStartSecondAnalysis(
        firstClock: Long,
        otherClock: Long,
    ) {
        // given
        val (first) = fakeAi(held(proposal()), ready(proposal()))
        val incidentId = incident()
        val analysis = server(firstClock) { launcher.analyzeNow(incidentId) }
        first.awaitStarted()
        val startedSecondsAgo = startedSecondsAgo(incidentId)

        // when
        server(otherClock) { runner.tick() }.get(WAIT_SECONDS, TimeUnit.SECONDS)
        first.release()
        analysis.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertAll(
            { assertTrue(startedSecondsAgo in 0..WAIT_SECONDS, "DB 시각과 ${startedSecondsAgo}초 차이") },
            { assertEquals(Outcome(1, 1, 1, "PROPOSED"), outcomeOf(incidentId)) },
        )
    }

    private fun server(
        clockMinutes: Long = 0,
        work: () -> Unit,
    ): CompletableFuture<Void> =
        CompletableFuture.runAsync(
            {
                serverClockMinutes.set(clockMinutes)
                work()
            },
            servers,
        )

    private fun fakeAi(vararg calls: FakeAiCall): List<FakeAiCall> {
        script = calls.toList()
        every { llmGateway.complete(any()) } answers {
            script[aiCalls.getAndIncrement().coerceAtMost(script.lastIndex)].answer()
        }
        return script
    }

    private fun proposal(
        cause: String = "검색 엔진 연결 실패로 색인 반영이 멈춤",
        deadLetterId: Long = deadLetter(),
    ): LlmResult = LlmResult("""{"cause":"$cause","deadLetterIds":[$deadLetterId]}""", "fake-llm", 3)

    private fun meetWhileCollecting() {
        val barrier = CyclicBarrier(SERVERS)
        every { dependencyProbe.searchEngineReady() } answers {
            barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
            false
        }
    }

    private fun awaitLockWaiter() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (count("select count(*) from pg_locks where not granted") == 0) {
            check(System.nanoTime() < deadline) { "행 잠금을 기다리는 서버가 없습니다." }
            Thread.sleep(LOCK_POLL_MILLIS)
        }
    }

    private fun fingerprint(): String = UUID.randomUUID().toString().take(16)

    private fun repeatAlert(fingerprint: String) {
        val labels = """{"alertname":"경보","project":"idolglow","rule_uid":"idolglow-dead-letter-pending"}"""
        val alert = """"status":"firing","fingerprint":"$fingerprint","startsAt":"2026-12-22T04:17:20Z""""
        receiveService.receive("""{"alerts":[{$alert,"labels":$labels}]}""".toByteArray())
    }

    private fun rewind(
        incidentId: Long,
        interval: String,
    ) {
        val sql =
            "update ops_incident set evidence_collected_at = evidence_collected_at - cast(? as interval), " +
                "analyzed_at = analyzed_at - cast(? as interval) where id = ?"
        jdbcTemplate.update(sql, interval, interval, incidentId)
    }

    private fun otherServerStarted(
        incidentId: Long,
        interval: String,
    ) {
        val sql =
            "update ops_incident set evidence_json = '{}', " +
                "evidence_collected_at = localtimestamp(6) - cast(? as interval) where id = ?"
        jdbcTemplate.update(sql, interval, incidentId)
    }

    private fun startedSecondsAgo(incidentId: Long): Long {
        val sql =
            "select round(extract(epoch from (localtimestamp(6) - evidence_collected_at))) " +
                "from ops_incident where id = ?"
        return number(sql, incidentId)
    }

    private fun evidenceOf(incidentId: Long): String =
        text("select evidence_collected_at || ' ' || evidence_json from ops_incident where id = ?", incidentId)

    private fun resultOf(incidentId: Long): String =
        text("select analysis_cause || ' / ' || proposed_dead_letter_ids from ops_incident where id = ?", incidentId)

    private fun outcomeOf(incidentId: Long): Outcome =
        Outcome(
            aiCalls = aiCalls.get(),
            evidences = events(incidentId, "EVIDENCE"),
            requests = count("select count(*) from ops_change_request where target = ?", "incident:$incidentId"),
            status = incidentStatus(incidentId),
        )

    enum class LateResult { ANSWER, FAILURE }

    private data class Outcome(
        val aiCalls: Int,
        val evidences: Int,
        val requests: Int,
        val status: String,
    )

    companion object {
        private const val SERVERS = 2
        private const val WAIT_SECONDS = 20L
        private const val LOCK_POLL_MILLIS = 20L
    }
}
