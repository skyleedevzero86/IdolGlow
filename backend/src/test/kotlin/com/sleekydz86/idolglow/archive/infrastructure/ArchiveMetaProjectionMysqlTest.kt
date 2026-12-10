package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.random.Random

@DisplayName("아카이브 조회용 메타와 실패 목록 저장 (MySQL)")
class ArchiveMetaProjectionMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveMetaProjectionService: ArchiveMetaProjectionService

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var applicationContext: ApplicationContext

    private val targetId = TARGET_BASE + Random.nextLong(TARGET_RANGE)

    @BeforeEach
    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from consumed_event where consumer_name like 'archive-%'")
    }

    @DisplayName("제목 200자와 요약 5,000자와 태그를 자르지 않고 저장한 그대로 읽는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun storesProjectionAtLimits(unit: String) {
        // given
        val title = unit.repeat(TITLE_LIMIT)
        val summary = unit.repeat(SUMMARY_LENGTH)
        val message = change(version = 1, title = title, summary = summary, tags = listOf("$unit 태그", "맛집"))

        // when
        val result = archiveMetaProjectionService.handle(message)

        // then
        assertEquals(EventMetaApplyResult.APPLIED, result)
        assertEquals(title, stored("title"))
        assertEquals(summary, stored("summary"))
        assertEquals("[\"$unit 태그\",\"맛집\"]", stored("tags"))
        assertEquals("travel|mustEat|1|0", stored(FLAGS))
    }

    @DisplayName("T10 제목이 201자면 DB 가 막고 아무것도 남지 않는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun rejectsTitleOverLimit(unit: String) {
        // given
        val message = change(version = 1, title = unit.repeat(TITLE_LIMIT + 1))

        // when
        assertThrows<DataIntegrityViolationException> { archiveMetaProjectionService.handle(message) }

        // then
        assertEquals(0, count("select count(*) from archive_meta_projection"))
        assertEquals(0, count("select count(*) from consumed_event where consumer_name like 'archive-%'"))
    }

    @DisplayName("P2 P3 P4 같은 변경과 늦게 온 변경은 반영하지 않고 삭제는 표시로 남는다")
    @Test
    fun appliesVersionRulesOnMysql() {
        // given
        val second = change(version = 2, title = "둘째 제목 😀")

        // when
        val results =
            listOf(
                archiveMetaProjectionService.handle(second),
                archiveMetaProjectionService.handle(second),
                archiveMetaProjectionService.handle(change(version = 1, title = "늦게 온 첫 제목")),
                archiveMetaProjectionService.handle(deletion(version = 3)),
            )

        // then
        assertEquals(
            listOf(
                EventMetaApplyResult.APPLIED,
                EventMetaApplyResult.DUPLICATE,
                EventMetaApplyResult.STALE,
                EventMetaApplyResult.APPLIED,
            ),
            results,
        )
        assertEquals("3|1|둘째 제목 😀", stored("concat(version, '|', deleted, '|', title)"))
        assertEquals(1, count("select count(*) from archive_meta_projection"))
    }

    @DisplayName("P9 MySQL에서도 삭제 표시를 한 지 기준 시각보다 오래된 줄만 지우고 기준 시각과 같은 줄, 새 삭제 표시, 살아 있는 줄은 남긴다")
    @Test
    fun purgesOnlyOldDeletedMarks() {
        // given
        val threshold = LocalDateTime.now().minusDays(7).truncatedTo(ChronoUnit.SECONDS)
        seedMark(targetId, deleted = true, updatedAt = threshold.minusSeconds(1))
        seedMark(targetId + 1, deleted = true, updatedAt = threshold)
        seedMark(targetId + 2, deleted = true, updatedAt = threshold.plusDays(6))
        seedMark(targetId + 3, deleted = false, updatedAt = threshold.minusDays(30))

        // when
        val purged = archiveMetaProjectionService.purgeDeletedBefore(threshold)

        // then
        assertEquals(1, purged)
        assertEquals(listOf(targetId + 1, targetId + 2, targetId + 3), remainingTargets())
    }

    @DisplayName("P6 실패 목록은 원문을 그대로 남기고 다시 처리는 한 번만 된다")
    @Test
    fun keepsDeadLetterAndReprocessesOnce() {
        // given
        val message = change(version = 1, title = "실패했던 글 😀 日本語 中文 İ")
        val payload = objectMapper.writeValueAsString(message)
        val failure = FailedArchiveChange(ArchiveMetaProjectionService.CONSUMER, payload, ERROR_TYPE, "unreadable-0-0")
        val fixture = GlowFeedFixture(applicationContext)
        val adminId = fixture.member().id
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("$adminId", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))

        // when
        val recorded = archiveDeadLetterService.record(failure)
        val recordedAgain = archiveDeadLetterService.record(failure)
        val pending = archiveDeadLetterService.list(pendingOnly = true).single()
        val reprocessed = archiveDeadLetterService.reprocess(pending.id)
        val again = assertThrows<CustomException> { archiveDeadLetterService.reprocess(pending.id) }
        val audits = count("select count(*) from admin_audit_logs where admin_user_id = $adminId")
        SecurityContextHolder.clearContext()
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        fixture.cleanup()

        // then
        assertEquals(listOf(true, false), listOf(recorded, recordedAgain))
        assertEquals(message.eventId, pending.eventId)
        assertEquals(payload, storedPayload())
        assertEquals(EventMetaApplyResult.APPLIED, reprocessed.result)
        assertNotNull(reprocessed.deadLetter.reprocessedAt)
        assertEquals("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED", again.getExceptionType().errorCode)
        assertEquals("실패했던 글 😀 日本語 中文 İ", stored("title"))
        assertEquals(0, archiveDeadLetterService.list(pendingOnly = true).size)
        assertEquals(1, count("select count(*) from archive_dead_letter"))
        assertEquals(1, audits)
    }

    private fun change(
        version: Long,
        title: String,
        summary: String = "요약",
        tags: List<String> = listOf("여행"),
        type: String = "CREATED",
    ): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = UUID.randomUUID().toString(),
            changeType = type,
            targetType = "ARTICLE",
            targetId = targetId,
            version = version,
            occurredAt = "2026-12-08T10:00:00+09:00",
            snapshot = ArchiveChangeSnapshot(title, summary, tags, "travel", "mustEat", true),
        )

    private fun deletion(version: Long): ArchiveChangeMessage =
        change(version = version, title = "", type = "DELETED").copy(snapshot = null)

    private fun seedMark(
        id: Long,
        deleted: Boolean,
        updatedAt: LocalDateTime,
    ) {
        archiveMetaProjectionService.handle(change(version = 1, title = "정리 대상 %s".format(id)).copy(targetId = id))
        if (deleted) archiveMetaProjectionService.handle(deletion(version = 2).copy(targetId = id))
        jdbcTemplate.update(
            "update archive_meta_projection set updated_at = ? where target_type = 'ARTICLE' and target_id = ?",
            Timestamp.valueOf(updatedAt),
            id,
        )
    }

    private fun remainingTargets(): List<Long> =
        jdbcTemplate.queryForList(
            "select target_id from archive_meta_projection order by target_id",
            Long::class.java,
        )

    private fun storedPayload(): String? =
        jdbcTemplate.queryForObject("select payload from archive_dead_letter", String::class.java)

    private fun stored(expression: String): String? =
        jdbcTemplate.queryForObject(
            "select $expression from archive_meta_projection where target_type = 'ARTICLE' and target_id = ?",
            String::class.java,
            targetId,
        )

    private fun count(sql: String): Int = jdbcTemplate.queryForObject(sql, Int::class.java)!!

    companion object {
        private const val FLAGS = "concat(archive_group, '|', archive_sub_menu, '|', members_only, '|', deleted)"
        private const val TITLE_LIMIT = 200
        private const val SUMMARY_LENGTH = 5_000
        private const val ERROR_TYPE = "org.springframework.dao.CannotAcquireLockException"
        private const val TARGET_BASE = 8_000_000L
        private const val TARGET_RANGE = 1_000_000L
    }
}
