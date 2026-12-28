package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.FakeKopisPastSource
import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunResult
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastRunLockPort
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import java.nio.file.Path
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@DisplayName("KOPIS 지난 공연 강제 종료와 이어 받기 (PostgreSQL)")
class KopisPastCrashPostgresTest {
    private val dataSource = KopisPastTestDatabase.connect()
    private val template = JdbcTemplate(dataSource)
    private val store = KopisPastJdbcStore(template, DataSourceTransactionManager(dataSource))

    @BeforeEach
    fun setUp() {
        KopisPastTestDatabase.reset(dataSource)
    }

    @AfterEach
    fun tearDown() {
        dataSource.destroy()
    }

    @DisplayName("다른 프로세스가 2쪽에서 강제 종료돼도 저장이 끝난 쪽 다음부터 받아 중복과 누락 없이 끝낸다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("BEFORE_SAVE,1,2,4", "DURING_SAVE,1,2,4", "AFTER_SAVE,2,3,3")
    fun resumesAfterProcessCrash(
        point: KopisPastCrashPoint,
        savedPages: Int,
        resumedFrom: Int,
        totalCalls: Int,
    ) {
        // given
        val exitCode = runUntilCrash(point)
        val crashed = store.findSegments().single()
        val savedAtCrash = store.countPerformances()
        val source = FakeKopisPastSource(mapOf(KopisPastCrashProgram.MONTH to 250))

        // when
        val result = collector(source).collect(listOf(KopisPastCrashProgram.MONTH), KopisPastRunMode.RESUME)

        // then
        assertEquals(KopisPastCrashProgram.EXIT_CODE, exitCode)
        assertEquals(listOf(savedPages, savedPages * 100), listOf(crashed.lastSavedPage, savedAtCrash))
        assertEquals(savedPages * 100, crashed.counts.received)
        assertEquals(KopisPastRunResult.Completed, result)
        assertEquals((resumedFrom..3).toList(), source.calls.map { it.second })
        assertEquals((0 until 250).map { "2024-01-$it" }.toSet(), savedIds().toSet())
        assertEquals(250, savedIds().size)
        assertEquals(totalCalls, store.usedCalls(LocalDate.now(KopisPastCrashProgram.CLOCK)))
    }

    private fun savedIds(): List<String> =
        template.queryForList("select kopis_id from kopis_past_performance", String::class.java)

    private fun collector(source: FakeKopisPastSource): KopisPastCollector {
        var nanos = 0L
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { nanos += it.toNanos() })
        val patientLock = KopisPastRunLockPort { acquireAfterCrash() }
        return KopisPastCollector(source, store, patientLock, pacer, KopisPastCrashProgram.CLOCK, dailyLimit = 300)
    }

    private fun acquireAfterCrash(): AutoCloseable? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        val lock = KopisPastRunLock(template)
        var lease = lock.tryAcquire()
        while (lease == null && System.nanoTime() < deadline) {
            Thread.sleep(50)
            lease = lock.tryAcquire()
        }
        return lease
    }

    private fun runUntilCrash(point: KopisPastCrashPoint): Int {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val program = KopisPastCrashProgram::class.java.name
        val connection = KopisPastTestDatabase.connection
        val builder = ProcessBuilder(java, "-Xmx128m", program, point.name).inheritIO()
        builder.environment() +=
            mapOf(
                "CLASSPATH" to System.getProperty("java.class.path"),
                "IDOLGLOW_T35_TEST_PG_URL" to connection.url,
                "IDOLGLOW_T35_TEST_PG_USER" to connection.username,
                "IDOLGLOW_T35_TEST_PG_PASSWORD" to connection.password,
            )
        val process = builder.start()
        check(process.waitFor(60, TimeUnit.SECONDS)) { process.destroyForcibly().let { "강제 종료 프로그램이 끝나지 않았습니다." } }
        return process.exitValue()
    }
}
