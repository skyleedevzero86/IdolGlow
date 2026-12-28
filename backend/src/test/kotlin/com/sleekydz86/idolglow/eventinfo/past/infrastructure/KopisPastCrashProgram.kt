package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.FakeKopisPastSource
import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastStorePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.sql.DataSource

enum class KopisPastCrashPoint { BEFORE_SAVE, DURING_SAVE, AFTER_SAVE }

object KopisPastCrashProgram {
    const val EXIT_CODE: Int = 137
    const val CRASH_PAGE: Int = 2
    val MONTH: YearMonth = YearMonth.of(2024, 1)
    val CLOCK: Clock = Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ZoneId.of("Asia/Seoul"))

    @JvmStatic
    fun main(args: Array<String>) {
        val point = KopisPastCrashPoint.valueOf(args.single())
        val dataSource = KopisPastTestDatabase.connect()
        val template = CrashingTemplate(dataSource, point)
        val store = CrashingStore(KopisPastJdbcStore(template, DataSourceTransactionManager(dataSource)), point)
        var nanos = 0L
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { nanos += it.toNanos() })
        val source = FakeKopisPastSource(mapOf(MONTH to 250))
        KopisPastCollector(source, store, KopisPastRunLock(template), pacer, CLOCK, dailyLimit = 300)
            .collect(listOf(MONTH), KopisPastRunMode.START)
    }

    fun crash(): Nothing {
        Runtime.getRuntime().halt(EXIT_CODE)
        error("강제 종료되지 않았습니다.")
    }
}

private class CrashingTemplate(
    dataSource: DataSource,
    private val point: KopisPastCrashPoint,
) : JdbcTemplate(dataSource) {
    override fun update(
        sql: String,
        vararg args: Any?,
    ): Int {
        val savesCrashPage = sql.startsWith("update kopis_past_segment") && args[1] == KopisPastCrashProgram.CRASH_PAGE
        if (point == KopisPastCrashPoint.DURING_SAVE && savesCrashPage) KopisPastCrashProgram.crash()
        return super.update(sql, *args)
    }
}

private class CrashingStore(
    private val store: KopisPastStorePort,
    private val point: KopisPastCrashPoint,
) : KopisPastStorePort by store {
    override fun savePage(
        segment: KopisPastSegment,
        rows: List<KopisPastRow>,
    ): KopisPastSegment {
        val crashes = segment.nextPage == KopisPastCrashProgram.CRASH_PAGE
        if (crashes && point == KopisPastCrashPoint.BEFORE_SAVE) KopisPastCrashProgram.crash()
        val saved = store.savePage(segment, rows)
        if (crashes && point == KopisPastCrashPoint.AFTER_SAVE) KopisPastCrashProgram.crash()
        return saved
    }
}
