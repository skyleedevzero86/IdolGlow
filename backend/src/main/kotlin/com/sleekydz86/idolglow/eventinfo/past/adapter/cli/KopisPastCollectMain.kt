package com.sleekydz86.idolglow.eventinfo.past.adapter.cli

import ch.qos.logback.classic.Level
import com.sleekydz86.idolglow.eventinfo.past.application.KopisCallPacer
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastCollector
import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunMode
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastSourcePort
import com.sleekydz86.idolglow.eventinfo.past.infrastructure.KopisPastJdbcStore
import com.sleekydz86.idolglow.eventinfo.past.infrastructure.KopisPastRunLock
import com.sleekydz86.idolglow.eventinfo.past.infrastructure.KopisPastSourceAdapter
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.SingleConnectionDataSource
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    (LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as ch.qos.logback.classic.Logger).level = Level.OFF
    exitProcess(KopisPastCollectCommand(System.getenv(), ::println).run(args.toList()))
}

class KopisPastCollectCommand(
    private val env: Map<String, String>,
    private val print: (String) -> Unit,
    private val allowedDatabase: String = KopisPastSettings.DATABASE_NAME,
    private val sourceOf: ((String) -> String) -> KopisPastSourcePort = { mask -> kopisSource(env, mask) },
) {
    private val clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    fun run(args: List<String>): Int =
        runCatching { execute(args.singleOrNull()) }
            .getOrElse { error ->
                val reasons = (listOf(error) + error.suppressed).map { "${it::class.simpleName}: ${it.message}" }
                print(mask("실행하지 못했습니다. ${reasons.joinToString(" / ")}"))
                EXIT_FAILED
            }

    private fun execute(command: String?): Int {
        require(command in COMMANDS) { "명령은 ${COMMANDS.joinToString(", ")} 가운데 하나여야 합니다." }
        val settings = KopisPastSettings.from(env, allowedDatabase)
        val dataSource =
            SingleConnectionDataSource(
                settings.databaseUrl,
                settings.databaseUser,
                settings.databasePassword,
                true,
            )
        try {
            return when (command) {
                PREPARE -> prepare(dataSource)
                START -> collect(dataSource, settings, KopisPastRunMode.START)
                RESUME -> collect(dataSource, settings, KopisPastRunMode.RESUME)
                else -> report(storeOf(dataSource))
            }
        } finally {
            dataSource.destroy()
        }
    }

    private fun prepare(dataSource: SingleConnectionDataSource): Int {
        val schema = ClassPathResource("db/kopis-past/postgres.sql")
        ResourceDatabasePopulator(false, false, Charsets.UTF_8.name(), schema).execute(dataSource)
        print("표를 준비했습니다. KOPIS 는 부르지 않았습니다.")
        return EXIT_OK
    }

    private fun collect(
        dataSource: SingleConnectionDataSource,
        settings: KopisPastSettings,
        mode: KopisPastRunMode,
    ): Int {
        val store = storeOf(dataSource)
        val collector =
            KopisPastCollector(
                source = sourceOf(::mask),
                store = store,
                runLock = KopisPastRunLock(JdbcTemplate(dataSource)),
                pacer = KopisCallPacer(),
                clock = clock,
                dailyLimit = settings.dailyLimit,
            )
        val result = collector.collect(MONTHS, mode)
        print(mask(KopisPastReport.resultLine(result)))
        report(store)
        return if (result.isExpected) EXIT_OK else EXIT_FAILED
    }

    private fun report(store: KopisPastJdbcStore): Int {
        KopisPastReport
            .lines(store.findSegments(), store.countPerformances(), store.usedCalls(LocalDate.now(clock)))
            .forEach { print(mask(it)) }
        return EXIT_OK
    }

    private fun storeOf(dataSource: SingleConnectionDataSource): KopisPastJdbcStore =
        KopisPastJdbcStore(JdbcTemplate(dataSource), DataSourceTransactionManager(dataSource))

    private fun mask(text: String): String = KopisPastSettings.mask(env, text)

    companion object {
        private const val PREPARE = "prepare"
        private const val START = "start"
        private const val RESUME = "resume"
        private const val STATUS = "status"
        private const val EXIT_OK = 0
        private const val EXIT_FAILED = 1
        private const val TARGET_YEAR = 2024
        private const val MONTHS_IN_YEAR = 12
        private val COMMANDS = listOf(PREPARE, START, RESUME, STATUS)
        private val MONTHS = (1..MONTHS_IN_YEAR).map { YearMonth.of(TARGET_YEAR, it) }
    }
}

private fun kopisSource(
    env: Map<String, String>,
    mask: (String) -> String,
): KopisPastSourcePort {
    val properties = KopisApiProperties(serviceKey = KopisPastSettings.serviceKeyOf(env))
    return KopisPastSourceAdapter.create(properties, mask = mask)
}
