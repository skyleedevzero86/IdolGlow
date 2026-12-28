package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.FakeKopisPastSource
import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunResult
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.SingleConnectionDataSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@DisplayName("KOPIS 지난 공연 연결 끊김과 이어 받기 (PostgreSQL)")
class KopisPastRecoveryPostgresTest {
    private val observer = KopisPastTestDatabase.connect()
    private val observerTemplate = JdbcTemplate(observer)
    private val observerStore = KopisPastJdbcStore(observerTemplate, DataSourceTransactionManager(observer))
    private val january = YearMonth.of(2024, 1)
    private val source = FakeKopisPastSource(mapOf(january to 250))
    private val clock = Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ZoneId.of("Asia/Seoul"))

    @BeforeEach
    fun setUp() {
        KopisPastTestDatabase.reset(observer)
    }

    @AfterEach
    fun tearDown() {
        observer.destroy()
    }

    @DisplayName("받고 나서 저장하기 전에 연결이 끊기면 그 쪽은 남지 않고 다음 실행이 그 쪽부터 받아 빠짐없이 끝낸다")
    @ParameterizedTest(name = "{0}쪽에서 끊김")
    @ValueSource(ints = [1, 2, 3])
    fun resumesAfterConnectionLoss(lostPage: Int) {
        // given
        val first = KopisPastTestDatabase.connect()
        val firstBackend = backendOf(first)
        source.onCall = { if (source.calls.size == lostPage) terminate(firstBackend) }

        // when
        assertThrows<DataAccessException> { collect(first, KopisPastRunMode.START) }
        val afterLoss = observerStore.findSegments().single()
        val savedAfterLoss = observerStore.countPerformances()
        source.onCall = {}
        val second = KopisPastTestDatabase.connect()
        val resumed = second.useAndDestroy { collect(it, KopisPastRunMode.RESUME) }

        // then
        assertEquals(KopisPastSegmentStatus.RUNNING, afterLoss.status)
        assertEquals(listOf(lostPage - 1, (lostPage - 1) * 100), listOf(afterLoss.lastSavedPage, savedAfterLoss))
        assertEquals(KopisPastRunResult.Completed, resumed)
        assertEquals(250, observerStore.countPerformances())
        assertEquals(250, observerStore.findSegments().single().counts.received)
        assertEquals(4, observerStore.usedCalls(LocalDate.of(2026, 12, 28)))
    }

    @DisplayName("연결이 끊겨 잠금을 잃은 프로그램은 다른 프로그램이 이어 받는 동안 저장하지 못한다")
    @Test
    fun lostHolderCannotWrite() {
        // given
        val first = KopisPastTestDatabase.connect()
        val firstLease = KopisPastRunLock(JdbcTemplate(first)).tryAcquire()
        val firstStore = storeOf(first)
        val running = firstStore.saveState(firstStore.prepareSegments(listOf(january)).single().start(null))
        terminate(backendOf(first))
        val second = KopisPastTestDatabase.connect()

        // when
        val secondResult = second.useAndDestroy { collect(it, KopisPastRunMode.RESUME) }
        assertThrows<DataAccessException> { firstStore.saveState(running.stopByFailure("늦은 저장")) }

        // then
        assertNotNull(firstLease)
        assertEquals(KopisPastRunResult.Completed, secondResult)
        assertEquals(KopisPastSegmentStatus.COMPLETED, observerStore.findSegments().single().status)
        assertEquals(250, observerStore.countPerformances())
    }

    @DisplayName("한 프로그램이 받는 도중 다른 프로그램을 시작하면 부르지 않고 끝난다")
    @Test
    fun secondProgramIsRefused() {
        // given
        val first = KopisPastTestDatabase.connect()
        val second = KopisPastTestDatabase.connect()
        val otherSource = FakeKopisPastSource(mapOf(january to 250))
        val results = mutableListOf<KopisPastRunResult>()
        source.onCall = { results += collect(second, KopisPastRunMode.RESUME, otherSource) }

        // when
        val firstResult = first.useAndDestroy { collect(it, KopisPastRunMode.START) }
        second.destroy()

        // then
        assertEquals(KopisPastRunResult.Completed, firstResult)
        assertEquals(List(3) { KopisPastRunResult.AlreadyRunning }, results)
        assertEquals(0, otherSource.calls.size)
        assertEquals(250, observerStore.countPerformances())
    }

    private fun collect(
        dataSource: SingleConnectionDataSource,
        mode: KopisPastRunMode,
        from: FakeKopisPastSource = source,
    ): KopisPastRunResult {
        var nanos = 0L
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { wait: Duration -> nanos += wait.toNanos() })
        val lock = KopisPastRunLock(JdbcTemplate(dataSource))
        return KopisPastCollector(from, storeOf(dataSource), lock, pacer, clock, dailyLimit = 300)
            .collect(listOf(january), mode)
    }

    private fun storeOf(dataSource: SingleConnectionDataSource): KopisPastJdbcStore =
        KopisPastJdbcStore(JdbcTemplate(dataSource), DataSourceTransactionManager(dataSource))

    private fun backendOf(dataSource: SingleConnectionDataSource): Int =
        JdbcTemplate(dataSource).queryForObject("select pg_backend_pid()", Int::class.java)!!

    private fun terminate(backend: Int) {
        observerTemplate.queryForObject("select pg_terminate_backend(?, 5000)", Boolean::class.java, backend)
    }

    private fun <T> SingleConnectionDataSource.useAndDestroy(block: (SingleConnectionDataSource) -> T): T =
        try {
            block(this)
        } finally {
            destroy()
        }
}
