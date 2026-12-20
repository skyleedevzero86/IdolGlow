package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.adapter.web.ArchivePlaceSeed
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceVisitor
import com.sleekydz86.idolglow.archive.infrastructure.ArchivePlaceViewMarkEntity
import com.sleekydz86.idolglow.archive.infrastructure.ArchivePlaceViewMarkKey
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.visit.application.SiteVisitQueryService
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("장소 열람 기록의 DB 하루 한 번 판정·발급 쿠키 확인·요청 제한·정리")
class ArchivePlaceViewIntegrityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var properties: ArchivePlaceViewProperties

    @Autowired private lateinit var service: ArchivePlaceViewService

    @Autowired private lateinit var rateLimiter: ArchivePlaceViewRateLimiter

    @Autowired private lateinit var cleanup: ArchivePlaceViewMarkCleanup

    @Autowired private lateinit var txService: ArchivePlaceViewTxService

    @Autowired private lateinit var guideRepository: ArchiveGuidePlaceRepository

    @Autowired private lateinit var viewRepository: ArchivePlaceViewRepository

    @Autowired private lateinit var siteVisitQueryService: SiteVisitQueryService

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var entityManager: EntityManager

    @Autowired private lateinit var meterRegistry: MeterRegistry

    private lateinit var seed: ArchivePlaceSeed
    private val issued = mutableListOf<String>()

    @BeforeEach
    fun setUp() {
        seed = ArchivePlaceSeed(jdbcTemplate)
        clean()
        properties.hmacKey = TEST_KEY
        rateLimiter.reset()
    }

    @AfterEach
    fun clean() {
        properties.hmacKey = ""
        properties.nextHmacKey = ""
        properties.nextHmacKeyFrom = null
        properties.rateLimitPerMinute = ArchivePlaceViewProperties.DEFAULT_RATE_LIMIT_PER_MINUTE
        service.clock = Clock.system(IdolGlowDateTimes.ZONE)
        rateLimiter.clock = Clock.system(IdolGlowDateTimes.ZONE)
        cleanup.clock = Clock.system(IdolGlowDateTimes.ZONE)
        jdbcTemplate.update("delete from archive_place_view_marks")
        jdbcTemplate.update("delete from archive_place_daily_views")
        issued.forEach { jdbcTemplate.update("delete from site_visitors where visitor_id = ?", it) }
        issued.clear()
        seed.clean()
    }

    @DisplayName("발급된 같은 방문자가 같은 장소·언어를 두 번 열어도 1 이고 다른 언어는 따로 1 이다")
    @Test
    fun duplicateViewCountsOnce() {
        // given
        val place = seed.place("dup")
        val visitor = ArchivePlaceVisitor(issue(), ADDRESS)

        // when
        val first = service.record(place, "en", visitor)
        val second = service.record(place, "en", visitor)
        service.record(place, "ja", visitor)

        // then
        assertTrue(first)
        assertFalse(second)
        assertEquals(1, views(place, "en"))
        assertEquals(1, views(place, "ja"))
    }

    @DisplayName("발급되지 않은 UUID 를 매번 바꿔도 같은 접속 주소면 하루 1 이고 발급된 쿠키는 각자 센다")
    @Test
    fun forgedCookiesFallBackToAddress() {
        // given
        val place = seed.place("forged")

        // when
        repeat(FORGED) { service.record(place, "ko", ArchivePlaceVisitor(UUID.randomUUID().toString(), ADDRESS)) }
        service.record(place, "ko", ArchivePlaceVisitor(issue(), ADDRESS))
        service.record(place, "ko", ArchivePlaceVisitor(issue(), ADDRESS))

        // then
        assertEquals(3, views(place, "ko"))
    }

    @DisplayName("서버를 다시 켜거나 서버가 두 대여도 같은 방문자는 하루 1 이다")
    @Test
    fun restartAndSecondInstanceKeepDecision() {
        // given
        val place = seed.place("instances")
        val visitor = ArchivePlaceVisitor(issue(), ADDRESS)
        service.record(place, "zh", visitor)

        // when
        val restarted = newInstance().record(place, "zh", visitor)
        val other = newInstance().record(place, "zh", ArchivePlaceVisitor(null, ADDRESS))
        val otherAgain = service.record(place, "zh", ArchivePlaceVisitor(null, ADDRESS))

        // then
        assertFalse(restarted)
        assertTrue(other)
        assertFalse(otherAgain)
        assertEquals(2, views(place, "zh"))
    }

    @DisplayName("같은 방문자의 동시 요청 20개는 1 이고 서로 다른 방문자 20명의 동시 요청은 20 이다")
    @Test
    fun concurrentRequests() {
        // given
        val same = seed.place("sameConcurrent")
        val many = seed.place("manyConcurrent")
        val visitor = ArchivePlaceVisitor(issue(), ADDRESS)
        val visitors = (1..THREADS).map { ArchivePlaceVisitor(issue(), "198.51.100.$it") }

        // when
        concurrently { service.record(same, "en", visitor) }
        concurrently { index -> service.record(many, "en", visitors[index]) }

        // then
        assertEquals(1, views(same, "en"))
        assertEquals(THREADS, views(many, "en"))
        assertEquals(THREADS + 1, marks())
    }

    @DisplayName("자정 앞뒤로 같은 방문자는 날짜마다 1 이고 날짜가 바뀌면 저장 값도 바뀐다")
    @Test
    fun dateChangeStartsNewDay() {
        // given
        val place = seed.place("midnight")
        val visitor = ArchivePlaceVisitor(issue(), ADDRESS)
        val beforeMidnight = ZonedDateTime.of(2026, 12, 20, 23, 59, 59, 0, IdolGlowDateTimes.ZONE)

        // when
        service.clock = Clock.fixed(beforeMidnight.toInstant(), IdolGlowDateTimes.ZONE)
        service.record(place, "ko", visitor)
        service.record(place, "ko", visitor)
        service.clock = Clock.fixed(beforeMidnight.plusSeconds(2).toInstant(), IdolGlowDateTimes.ZONE)
        service.record(place, "ko", visitor)

        // then
        val rows = jdbcTemplate.queryForList("select view_date, visitor_hash from archive_place_view_marks")
        assertEquals(2, rows.size)
        assertNotEquals(rows[0]["visitor_hash"], rows[1]["visitor_hash"])
        assertEquals(1, viewsOn(place, LocalDate.of(2026, 12, 20)))
        assertEquals(1, viewsOn(place, LocalDate.of(2026, 12, 21)))
    }

    @DisplayName("한 접속 주소는 설정한 분당 한도까지만 세고 다음 분에 다시 센다")
    @Test
    fun rateLimitPerAddress() {
        // given
        val place = seed.place("limited")
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 5, 0, IdolGlowDateTimes.ZONE)
        properties.rateLimitPerMinute = LIMIT
        rateLimiter.clock = Clock.fixed(now.toInstant(), IdolGlowDateTimes.ZONE)

        // when
        val results = (1..LIMIT + 2).map { service.record(place, "en", ArchivePlaceVisitor(issue(), ADDRESS)) }
        val otherAddress = service.record(place, "en", ArchivePlaceVisitor(issue(), "192.0.2.44"))
        rateLimiter.clock = Clock.fixed(now.plusSeconds(60).toInstant(), IdolGlowDateTimes.ZONE)
        val nextMinute = service.record(place, "en", ArchivePlaceVisitor(issue(), ADDRESS))

        // then
        assertEquals(List(LIMIT) { true } + listOf(false, false), results)
        assertTrue(otherAddress)
        assertTrue(nextMinute)
        assertEquals(LIMIT + 2, views(place, "en"))
    }

    @DisplayName("열람 수 갱신이 실패하면 판정 표시도 남지 않고 다음 요청이 센다")
    @Test
    fun failedCountRollsBackMark() {
        // given
        val place = seed.place("failing")
        val date = LocalDate.now(IdolGlowDateTimes.ZONE)
        val failing = ArchivePlaceViewTxService(FailingAddRepository(viewRepository), transactionManager)
        val hash = "a".repeat(HASH_LENGTH)

        // when
        assertThrows(IllegalStateException::class.java) { failing.recordOnce(date, hash, place, "ja") }
        val marksAfterFailure = marks()
        val retried = txService.recordOnce(date, hash, place, "ja")

        // then
        assertEquals(0, marksAfterFailure)
        assertTrue(retried)
        assertEquals(1, views(place, "ja"))
    }

    @DisplayName("열람 수 갱신 SQL 이 DB 오류로 실패하면 판정 표시도 롤백되고 다음 요청이 센다")
    @Test
    fun sqlErrorRollsBackMark() {
        // given
        val place = seed.place("sqlError")
        val date = LocalDate.now(IdolGlowDateTimes.ZONE)
        val failing = ArchivePlaceViewTxService(SqlErrorAddRepository(viewRepository, jdbcTemplate), transactionManager)
        val hash = "d".repeat(HASH_LENGTH)

        // when
        assertThrows(DataAccessException::class.java) { failing.recordOnce(date, hash, place, "zh") }
        val marksAfterFailure = marks()
        val retried = txService.recordOnce(date, hash, place, "zh")

        // then
        assertEquals(0, marksAfterFailure)
        assertTrue(retried)
        assertEquals(1, views(place, "zh"))
    }

    @DisplayName("트랜잭션 관리자는 JPA 것이고 JDBC 로 넣은 표시를 같은 트랜잭션의 JPA 가 보며 롤백하면 함께 사라진다")
    @Test
    fun jpaAndJdbcShareTransaction() {
        // given
        val place = seed.place("shared")
        val date = LocalDate.now(IdolGlowDateTimes.ZONE)
        val hash = "e".repeat(HASH_LENGTH)

        // when
        val seenByJpa =
            TransactionTemplate(transactionManager).execute { status ->
                viewRepository.markFirstView(date, hash, place, "en")
                val key = ArchivePlaceViewMarkKey(date, hash, place, "en")
                val found = entityManager.find(ArchivePlaceViewMarkEntity::class.java, key) != null
                status.setRollbackOnly()
                found
            }

        // then
        assertInstanceOf(JpaTransactionManager::class.java, transactionManager)
        assertEquals(true, seenByJpa)
        assertEquals(0, marks())
    }

    @DisplayName("키가 없으면 서버는 응답하되 키 상태 지표가 0 이고 key_missing 이 늘며 키를 넣으면 1 이 된다")
    @Test
    fun missingKeyVisibleInMetrics() {
        // given
        val place = seed.place("metric")
        val before = keyMissingCount()

        // when
        properties.hmacKey = ""
        val readyWithoutKey = keyReady()
        val counted = service.record(place, "ko", ArchivePlaceVisitor(null, ADDRESS))
        val missingAfter = keyMissingCount()
        properties.hmacKey = TEST_KEY
        val readyWithKey = keyReady()

        // then
        assertFalse(counted)
        assertEquals(0.0, readyWithoutKey)
        assertEquals(before + 1, missingAfter)
        assertEquals(1.0, readyWithKey)
        assertEquals(0, marks())
    }

    @DisplayName("정리는 이틀 이상 지난 표시만 지우고 오늘·어제 표시와 열람 수는 남긴다")
    @Test
    fun cleanupKeepsTodayAndYesterday() {
        // given
        val place = seed.place("cleanup")
        val today = LocalDate.of(2026, 12, 20)
        (0L..3L).forEach { insertMark(today.minusDays(it), place) }
        jdbcTemplate.update(
            "insert into archive_place_daily_views (view_date, place_id, locale, view_count) values (?, ?, 'ko', 5)",
            today.minusDays(3),
            place,
        )
        val cleanupAt = today.atTime(4, 20).atZone(IdolGlowDateTimes.ZONE).toInstant()
        cleanup.clock = Clock.fixed(cleanupAt, IdolGlowDateTimes.ZONE)

        // when
        val deleted = cleanup.purge()

        // then
        assertEquals(2, deleted)
        assertEquals(
            listOf(today.minusDays(1), today),
            jdbcTemplate.queryForList(
                "select view_date from archive_place_view_marks order by view_date",
                LocalDate::class.java,
            ),
        )
        assertEquals(5, views(place, "ko"))
    }

    @DisplayName("판정 표시에는 쿠키·접속 주소 원문이 없고 64자 16진수 값만 있다")
    @Test
    fun storesNoRawValues() {
        // given
        val place = seed.place("raw")
        val cookie = issue()

        // when
        service.record(place, "en", ArchivePlaceVisitor(cookie, ADDRESS))
        service.record(place, "en", ArchivePlaceVisitor(null, "192.0.2.77"))

        // then
        val stored = jdbcTemplate.queryForList("select visitor_hash from archive_place_view_marks", String::class.java)
        assertEquals(2, stored.size)
        stored.forEach { value ->
            assertTrue(value.matches(Regex("^[0-9a-f]{64}$")), value)
            assertFalse(value.contains(cookie.replace("-", "")))
        }
        val columns =
            jdbcTemplate.queryForList(
                "select column_name from information_schema.columns where table_schema = 'public' " +
                    "and table_name = 'archive_place_view_marks' order by column_name",
                String::class.java,
            )
        assertEquals(listOf("locale", "place_id", "view_date", "visitor_hash"), columns)
    }

    @DisplayName("HMAC 키가 없거나 32바이트보다 짧으면 임의 값으로 세지 않고 아무것도 남기지 않는다")
    @Test
    fun missingOrShortKeyCountsNothing() {
        // given
        val place = seed.place("nokey")
        val visitor = ArchivePlaceVisitor(issue(), ADDRESS)

        // when
        properties.hmacKey = ""
        val missing = service.record(place, "ko", visitor)
        properties.hmacKey = Base64.getEncoder().encodeToString(ByteArray(SHORT_KEY_BYTES))
        val short = service.record(place, "ko", visitor)

        // then
        assertFalse(missing)
        assertFalse(short)
        assertEquals(0, marks())
        assertEquals(0, views(place, "ko"))
    }

    private fun newInstance(): ArchivePlaceViewService =
        ArchivePlaceViewService(
            guideRepository,
            viewRepository,
            ArchivePlaceViewCounter(
                ArchivePlaceViewHasher(properties),
                ArchivePlaceViewRateLimiter(properties),
                ArchivePlaceViewTxService(viewRepository, transactionManager),
                siteVisitQueryService,
                SimpleMeterRegistry(),
            ),
        )

    private fun concurrently(action: (Int) -> Unit) {
        val pool = Executors.newFixedThreadPool(THREADS)
        val futures = pool.invokeAll((0 until THREADS).map { index -> Callable { action(index) } })
        pool.shutdown()
        pool.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)
        futures.forEach { it.get() }
    }

    private fun issue(): String {
        val visitorId = UUID.randomUUID().toString()
        val today = LocalDate.now(IdolGlowDateTimes.ZONE)
        jdbcTemplate.update(
            "insert into site_visitors (visitor_id, first_visit_date, last_visit_date, created_at, updated_at) " +
                "values (?, ?, ?, current_timestamp, current_timestamp)",
            visitorId,
            today,
            today,
        )
        issued += visitorId
        return visitorId
    }

    private fun insertMark(
        date: LocalDate,
        place: Long,
    ) {
        jdbcTemplate.update(
            "insert into archive_place_view_marks (view_date, visitor_hash, place_id, locale) values (?, ?, ?, 'ko')",
            date,
            date.toString().replace("-", "").padEnd(HASH_LENGTH, '0'),
            place,
        )
    }

    private fun views(
        place: Long,
        locale: String,
    ): Int =
        jdbcTemplate.queryForObject(
            "select coalesce(sum(view_count), 0) from archive_place_daily_views where place_id = ? and locale = ?",
            Int::class.java,
            place,
            locale,
        )!!

    private fun viewsOn(
        place: Long,
        date: LocalDate,
    ): Int =
        jdbcTemplate.queryForObject(
            "select coalesce(sum(view_count), 0) from archive_place_daily_views where place_id = ? and view_date = ?",
            Int::class.java,
            place,
            date,
        )!!

    private fun marks(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_place_view_marks", Int::class.java)!!

    private fun keyReady(): Double = meterRegistry.get(ArchivePlaceViewCounter.KEY_READY_METRIC).gauge().value()

    private fun keyMissingCount(): Double =
        meterRegistry
            .find(ArchivePlaceViewCounter.METRIC)
            .tag("result", ArchivePlaceViewCounter.KEY_MISSING)
            .counter()
            ?.count() ?: 0.0

    private class SqlErrorAddRepository(
        private val delegate: ArchivePlaceViewRepository,
        private val jdbcTemplate: JdbcTemplate,
    ) : ArchivePlaceViewRepository by delegate {
        override fun addOneView(
            date: LocalDate,
            placeId: Long,
            locale: String,
        ): Boolean =
            jdbcTemplate.update(
                "update archive_place_daily_views set view_count = null where place_id = ?",
                placeId,
            ) == 1
    }

    private class FailingAddRepository(
        private val delegate: ArchivePlaceViewRepository,
    ) : ArchivePlaceViewRepository by delegate {
        override fun addOneView(
            date: LocalDate,
            placeId: Long,
            locale: String,
        ): Boolean = false
    }

    companion object {
        private const val ADDRESS = "203.0.113.7"
        private const val FORGED = 5
        private const val THREADS = 20
        private const val LIMIT = 3
        private const val HASH_LENGTH = 64
        private const val SHORT_KEY_BYTES = 16
        private const val WAIT_SECONDS = 30L
        private val TEST_KEY: String =
            Base64.getEncoder().encodeToString(ByteArray(48).also { SecureRandom().nextBytes(it) })
    }
}
