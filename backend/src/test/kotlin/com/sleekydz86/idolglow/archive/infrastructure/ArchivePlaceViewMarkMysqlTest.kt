package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.adapter.web.ArchivePlaceSeed
import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewTxService
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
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
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("MySQL 에서 장소 열람 하루 한 번 표시 저장·중복 판정·롤백·동시 요청·정리")
class ArchivePlaceViewMarkMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var txService: ArchivePlaceViewTxService

    @Autowired private lateinit var viewRepository: ArchivePlaceViewRepository

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Autowired private lateinit var entityManager: EntityManager

    private lateinit var seed: ArchivePlaceSeed

    private val date = LocalDate.of(2026, 12, 20)

    @BeforeEach
    fun setUp() {
        seed = ArchivePlaceSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_place_view_marks")
        jdbcTemplate.update("delete from archive_place_daily_views")
        seed.clean()
    }

    @DisplayName("같은 날짜·값·장소·언어는 한 번만 세고 다른 언어는 따로 센다")
    @Test
    fun countsOncePerMark() {
        // given
        val place = seed.place("mysqlMark")
        val hash = "b".repeat(HASH_LENGTH)

        // when
        val first = txService.recordOnce(date, hash, place, "ko")
        val again = txService.recordOnce(date, hash, place, "ko")
        val otherLocale = txService.recordOnce(date, hash, place, "zh")

        // then
        assertTrue(first)
        assertFalse(again)
        assertTrue(otherLocale)
        assertEquals(1, views(place, "ko"))
        assertEquals(1, views(place, "zh"))
        assertEquals(2, marks())
    }

    @DisplayName("같은 값의 동시 요청 20개는 1 이고 서로 다른 값 20개의 동시 요청은 20 이며 표시 수와 열람 수가 같다")
    @Test
    fun concurrentRequests() {
        // given
        val same = seed.place("mysqlSame")
        val distinct = seed.place("mysqlDistinct")

        // when
        val sameResults = concurrently { txService.recordOnce(date, "f".repeat(HASH_LENGTH), same, "en") }
        val distinctResults =
            concurrently { txService.recordOnce(date, it.toString().padStart(HASH_LENGTH, '0'), distinct, "en") }

        // then
        assertEquals(1, sameResults.count { it })
        assertEquals(THREADS, distinctResults.count { it })
        assertEquals(1, views(same, "en"))
        assertEquals(THREADS, views(distinct, "en"))
        assertEquals(THREADS + 1, marks())
    }

    @DisplayName("열람 수 갱신이 0 행이거나 DB 오류면 판정 표시도 롤백되고 다음 요청이 센다")
    @Test
    fun failedCountRollsBackMark() {
        // given
        val place = seed.place("mysqlFailing")
        val noRow = ArchivePlaceViewTxService(NoRowAddRepository(viewRepository), transactionManager)
        val sqlErrorRepository = SqlErrorAddRepository(viewRepository, jdbcTemplate)
        val sqlError = ArchivePlaceViewTxService(sqlErrorRepository, transactionManager)
        val hash = "a".repeat(HASH_LENGTH)

        // when
        assertThrows(IllegalStateException::class.java) { noRow.recordOnce(date, hash, place, "ja") }
        val marksAfterNoRow = marks()
        assertThrows(DataAccessException::class.java) { sqlError.recordOnce(date, hash, place, "ja") }
        val marksAfterSqlError = marks()
        val retried = txService.recordOnce(date, hash, place, "ja")

        // then
        assertEquals(0, marksAfterNoRow)
        assertEquals(0, marksAfterSqlError)
        assertTrue(retried)
        assertEquals(1, views(place, "ja"))
    }

    @DisplayName("트랜잭션 관리자는 JPA 것이고 JDBC 로 넣은 표시를 같은 트랜잭션의 JPA 가 보며 롤백하면 함께 사라진다")
    @Test
    fun jpaAndJdbcShareTransaction() {
        // given
        val place = seed.place("mysqlShared")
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

    @DisplayName("기준 날짜보다 앞선 표시만 지운다")
    @Test
    fun deletesMarksBeforeDate() {
        // given
        val place = seed.place("mysqlCleanup")
        (0L..2L).forEach { txService.recordOnce(date.minusDays(it), "c".repeat(HASH_LENGTH), place, "en") }

        // when
        val deleted = viewRepository.deleteMarksBefore(date.minusDays(1))

        // then
        assertEquals(1, deleted)
        assertEquals(3, views(place, "en"))
    }

    private fun concurrently(action: (Int) -> Boolean): List<Boolean> {
        val pool = Executors.newFixedThreadPool(THREADS)
        try {
            val futures = pool.invokeAll((1..THREADS).map { index -> Callable { action(index) } })
            return futures.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun marks(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_place_view_marks", Int::class.java)!!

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

    private class NoRowAddRepository(
        private val delegate: ArchivePlaceViewRepository,
    ) : ArchivePlaceViewRepository by delegate {
        override fun addOneView(
            date: LocalDate,
            placeId: Long,
            locale: String,
        ): Boolean = false
    }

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

    companion object {
        private const val HASH_LENGTH = 64
        private const val THREADS = 20
        private const val WAIT_SECONDS = 30L
    }
}
