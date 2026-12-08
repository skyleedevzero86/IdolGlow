package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("같은 학교와 글을 동시에 바꿀 때의 버전 (MySQL)")
class ArchiveConcurrentChangeMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var archiveMetaProjectionService: ArchiveMetaProjectionService

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var fixture: GlowFeedFixture

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from consumed_event where consumer_name like 'archive-%'")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        fixture.cleanup()
    }

    @DisplayName("동시에 들어온 학교 수정 두 건은 서로 다른 버전을 받는다")
    @Test
    fun concurrentSchoolUpdatesGetDistinctVersions() {
        // given
        val input = ArchiveSchoolFixtures.input()
        val id = asAdmin { archiveSchoolAdminService.createSchool(input).id }

        // when
        (1..ROUNDS).forEach { round ->
            together(
                listOf("가", "나").map { side ->
                    { archiveSchoolAdminService.updateSchool(id, input.copy(name = "학교 $round$side")) }
                },
            )
        }

        // then
        val expected = (1L..(1 + ROUNDS * 2)).toList()
        assertEquals(expected, outboxVersions("SCHOOL", id))
        assertEquals(expected.last(), stored("select version from archive_schools where id = ?", id))
    }

    @DisplayName("동시에 들어온 글 분류 변경 두 건은 서로 다른 버전을 받는다")
    @Test
    fun concurrentClassificationsGetDistinctVersions() {
        // given
        val article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 동시 변경 글")

        // when
        (1..ROUNDS).forEach { round ->
            val pair = if (round % 2 == 1) TRAVEL_PAIR else GLOW_PAIR
            together(
                pair.map { command ->
                    { classificationService.classify(article.issueSlug, article.articleSlug, command) }
                },
            )
        }

        // then
        val expected = (1L..(ROUNDS * 2)).toList()
        assertEquals(expected, outboxVersions("ARTICLE", article.id))
        assertEquals(expected.last(), stored("select archive_version from idolglow_articles where id = ?", article.id))
    }

    @DisplayName("T12 MySQL에서도 같은 대상의 버전 2 와 3 을 같은 순간에 받으면 3 이 남는다")
    @Test
    fun concurrentMetaVersionsKeepNewest() {
        // given
        val targets = (1..ROUNDS).map { META_TARGET_BASE + it }
        targets.forEach { archiveMetaProjectionService.handle(change(it, 1)) }

        // when
        targets.forEach { target ->
            together(listOf(2L, 3L).map { version -> { archiveMetaProjectionService.handle(change(target, version)) } })
        }

        // then
        val versions =
            jdbcTemplate.queryForList(
                "select version from archive_meta_projection where target_id > ? order by target_id",
                Long::class.java,
                META_TARGET_BASE,
            )
        assertEquals(List(ROUNDS) { 3L }, versions)
    }

    @DisplayName("T13 MySQL에서도 같은 실패 건을 같은 순간에 두 번 다시 처리하면 하나만 성공하고 감사 기록도 하나다")
    @Test
    fun concurrentReprocessSucceedsOnce() {
        // given
        val ids = (1..ROUNDS).map { deadLetterId(change(META_TARGET_BASE + ROUNDS + it, 1)) }

        // when
        val outcomes = ids.map { id -> together(listOf(1, 2).map { { reprocessOutcome(id) } }).map { "$it" }.sorted() }

        // then
        assertEquals(List(ROUNDS) { listOf("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED", REPROCESSED) }, outcomes)
        assertEquals(
            ROUNDS,
            jdbcTemplate.queryForObject(
                "select count(*) from admin_audit_logs where admin_user_id = ? and action_code = ?",
                Int::class.java,
                adminId,
                "ARCHIVE_DEAD_LETTER_REPROCESS",
            ),
        )
    }

    private fun reprocessOutcome(id: Long): String =
        try {
            archiveDeadLetterService.reprocess(id)
            REPROCESSED
        } catch (e: CustomException) {
            e.getExceptionType().errorCode
        }

    private fun deadLetterId(message: ArchiveChangeMessage): Long {
        val payload = objectMapper.writeValueAsString(message)
        archiveDeadLetterService.record(
            FailedArchiveChange(ArchiveMetaProjectionService.CONSUMER, payload, ERROR_TYPE, message.eventId),
        )
        return stored("select id from archive_dead_letter where event_id = ?", message.eventId)
    }

    private fun change(
        target: Long,
        version: Long,
    ): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = UUID.randomUUID().toString(),
            changeType = if (version == 1L) "CREATED" else "UPDATED",
            targetType = "ARTICLE",
            targetId = target,
            version = version,
            occurredAt = "2026-12-08T10:00:00+09:00",
            snapshot = ArchiveChangeSnapshot("버전 $version", "요약", listOf("여행"), "travel", "mustEat", false),
        )

    private fun together(calls: List<() -> Any>): List<Any> {
        val pool = Executors.newFixedThreadPool(calls.size)
        val barrier = CyclicBarrier(calls.size)
        val tasks =
            calls.map { call ->
                Callable {
                    barrier.await(10, TimeUnit.SECONDS)
                    asAdmin(call)
                }
            }
        val results = pool.invokeAll(tasks).map { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()
        return results
    }

    private fun <T> asAdmin(call: () -> T): T {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("$adminId", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        try {
            return call()
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    private fun outboxVersions(
        targetType: String,
        id: Long,
    ): List<Long> =
        jdbcTemplate.queryForList(
            "select version from archive_outbox where target_type = ? and target_id = ? order by version, id",
            Long::class.java,
            targetType,
            id,
        )

    private fun stored(
        sql: String,
        id: Any,
    ): Long = jdbcTemplate.queryForObject(sql, Long::class.java, id)!!

    companion object {
        private const val META_TARGET_BASE = 9_500_000L
        private const val REPROCESSED = "REPROCESSED"
        private const val ERROR_TYPE = "org.springframework.dao.CannotAcquireLockException"
        private const val ROUNDS = 10
        private val TRAVEL_PAIR =
            listOf(
                ArchiveClassificationCommand("travel", "mustEat", false),
                ArchiveClassificationCommand("travel", "travelExperience", false),
            )
        private val GLOW_PAIR =
            listOf(
                ArchiveClassificationCommand("glow", "academy", false),
                ArchiveClassificationCommand("glow", "schoolExperience", false),
            )
    }
}
