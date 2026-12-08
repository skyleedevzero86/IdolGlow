package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.adapter.kafka.ArchiveMetaKafkaListener
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

@DisplayName("아카이브 조회용 메타 반영 (Postgres)")
class ArchiveMetaProjectionPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var archiveMetaProjectionService: ArchiveMetaProjectionService

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val targetId = TARGET_BASE + Random.nextLong(TARGET_RANGE)

    @BeforeEach
    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from consumed_event where consumer_name = ?", ArchiveMetaProjectionService.CONSUMER)
    }

    @DisplayName("P1 버전 1, 2 를 차례로 받으면 2 의 내용이 남는다")
    @Test
    fun appliesNewerVersion() {
        // given
        val first = change(version = 1, title = "첫 제목")
        val second = change(version = 2, title = "둘째 제목 😀 日本語 中文", type = "UPDATED")

        // when
        val results = listOf(first, second).map(archiveMetaProjectionService::handle)

        // then
        assertEquals(listOf(EventMetaApplyResult.APPLIED, EventMetaApplyResult.APPLIED), results)
        assertEquals(Row(2, false, "둘째 제목 😀 日本語 中文", "요약", """["여행","맛집"]""", "travel", "mustEat", true), row())
        assertEquals(1, rowCount())
    }

    @DisplayName("P2 버전 2 뒤에 온 버전 1 과 같은 버전 2 는 반영하지 않고 넘긴다")
    @Test
    fun skipsOlderOrSameVersion() {
        // given
        archiveMetaProjectionService.handle(change(version = 2, title = "둘째 제목"))

        // when
        val older = archiveMetaProjectionService.handle(change(version = 1, title = "늦게 온 첫 제목"))
        val same = archiveMetaProjectionService.handle(change(version = 2, title = "같은 버전의 다른 제목"))

        // then
        assertEquals(EventMetaApplyResult.STALE, older)
        assertEquals(EventMetaApplyResult.STALE, same)
        assertEquals(2L to "둘째 제목", row().version to row().title)
        assertEquals(1, rowCount())
    }

    @DisplayName("P3 같은 변경을 두 번 받아도 한 번 받은 것과 같다")
    @Test
    fun appliesSameEventOnce() {
        // given
        val message = change(version = 1, title = "첫 제목")

        // when
        val first = archiveMetaProjectionService.handle(message)
        val again = archiveMetaProjectionService.handle(message)

        // then
        assertEquals(EventMetaApplyResult.APPLIED, first)
        assertEquals(EventMetaApplyResult.DUPLICATE, again)
        assertEquals(1, rowCount())
        assertEquals(1, consumedCount(message.eventId))
    }

    @DisplayName("P4 삭제 버전 3 뒤에 수정 버전 2 가 와도 삭제된 채로 남는다")
    @Test
    fun staleUpdateDoesNotReviveDeleted() {
        // given
        archiveMetaProjectionService.handle(change(version = 1, title = "첫 제목"))
        val deleted = archiveMetaProjectionService.handle(deletion(version = 3))

        // when
        val late = archiveMetaProjectionService.handle(change(version = 2, title = "늦게 온 수정", type = "UPDATED"))

        // then
        assertEquals(EventMetaApplyResult.APPLIED, deleted)
        assertEquals(EventMetaApplyResult.STALE, late)
        assertEquals(3L to true, row().version to row().deleted)
    }

    @DisplayName("P4 삭제가 먼저 와도 삭제 표시가 남아 더 낮은 버전의 등록이 되살리지 못한다")
    @Test
    fun deletionFirstLeavesMark() {
        // given
        val deletion = deletion(version = 2)

        // when
        val deleted = archiveMetaProjectionService.handle(deletion)
        val late = archiveMetaProjectionService.handle(change(version = 1, title = "늦게 온 등록"))

        // then
        assertEquals(EventMetaApplyResult.APPLIED, deleted)
        assertEquals(EventMetaApplyResult.STALE, late)
        assertEquals(2L to true, row().version to row().deleted)
        assertEquals(1, rowCount())
    }

    @DisplayName("삭제보다 높은 버전의 등록은 다시 보이게 한다")
    @Test
    fun newerCreationAfterDeletionIsVisible() {
        // given
        archiveMetaProjectionService.handle(change(version = 1, title = "첫 제목"))
        archiveMetaProjectionService.handle(deletion(version = 2))

        // when
        val result = archiveMetaProjectionService.handle(change(version = 3, title = "다시 넣은 글"))

        // then
        assertEquals(EventMetaApplyResult.APPLIED, result)
        assertEquals(Triple(3L, false, "다시 넣은 글"), Triple(row().version, row().deleted, row().title))
    }

    @DisplayName("P9 삭제 표시를 한 지 기준 시각보다 오래된 줄만 지우고 기준 시각과 같은 줄, 새 삭제 표시, 살아 있는 줄은 남긴다")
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

    @DisplayName("대상 종류를 모르는 변경은 오류가 나고 아무것도 남기지 않는다")
    @Test
    fun unknownTargetTypeLeavesNothing() {
        // given
        val message = change(version = 1, title = "첫 제목").copy(targetType = "COURSE")

        // when
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(message) }

        // then
        assertEquals(0, rowCount())
        assertEquals(0, consumedCount(message.eventId))
    }

    @DisplayName("L1 같은 대상의 버전 2 와 3 을 같은 순간에 받아도 3 이 남는다")
    @Test
    fun concurrentVersionsKeepNewest() {
        // given
        val targets = (1..CONCURRENT_ROUNDS).map { targetId + it }
        targets.forEach { archiveMetaProjectionService.handle(change(version = 1, title = "첫 제목").copy(targetId = it)) }
        val pool = Executors.newFixedThreadPool(2)

        // when
        targets.forEach { target ->
            val barrier = CyclicBarrier(2)
            val tasks =
                listOf(2L, 3L).map { version ->
                    pool.submit {
                        barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        val title = "버전 %d".format(version)
                        archiveMetaProjectionService.handle(
                            change(version = version, title = title, type = "UPDATED").copy(targetId = target),
                        )
                    }
                }
            tasks.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        }
        pool.shutdown()

        // then
        val versions =
            jdbcTemplate.queryForList(
                "select version from archive_meta_projection where target_id > ? order by target_id",
                Long::class.java,
                targetId,
            )
        assertEquals(List(CONCURRENT_ROUNDS) { 3L }, versions)
    }

    @DisplayName("L4 변경 ID 가 빈 변경은 오류가 나고 아무것도 남기지 않는다")
    @Test
    fun blankEventIdLeavesNothing() {
        // given
        val blank = change(version = 1, title = "첫 제목").copy(eventId = "")
        val spaces = change(version = 1, title = "둘째 제목").copy(eventId = "   ", targetId = targetId + 1)

        // when
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(blank) }
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(spaces) }

        // then
        assertEquals(0, rowCount())
        assertEquals(0, consumedCount(""))
        assertEquals(0, consumedCount("   "))
    }

    @DisplayName("내용이 없는 등록은 오류가 나고 아무것도 남기지 않는다")
    @Test
    fun creationWithoutSnapshotLeavesNothing() {
        // given
        val message = change(version = 1, title = "첫 제목").copy(snapshot = null)

        // when
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(message) }

        // then
        assertEquals(0, rowCount())
        assertEquals(0, consumedCount(message.eventId))
    }

    @DisplayName("T7 변경 종류를 모르는 변경은 오류가 나고 이미 있던 내용을 바꾸지 않는다")
    @Test
    fun unknownChangeTypeKeepsCurrent() {
        // given
        archiveMetaProjectionService.handle(change(version = 1, title = "첫 제목"))
        val unknown = change(version = 2, title = "둘째 제목", type = "RENAMED")

        // when
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(unknown) }

        // then
        assertEquals(1L to "첫 제목", row().version to row().title)
        assertEquals(0, consumedCount(unknown.eventId))
    }

    @DisplayName("T8 내용이 없는 수정은 오류가 나고 이미 있던 내용을 바꾸지 않는다")
    @Test
    fun updateWithoutSnapshotKeepsCurrent() {
        // given
        archiveMetaProjectionService.handle(change(version = 1, title = "첫 제목"))
        val empty = change(version = 2, title = "", type = "UPDATED").copy(snapshot = null)

        // when
        assertThrows<IllegalArgumentException> { archiveMetaProjectionService.handle(empty) }

        // then
        assertEquals(1L to "첫 제목", row().version to row().title)
        assertEquals(0, consumedCount(empty.eventId))
    }

    @DisplayName("O1 설정이 꺼져 있으면 중계기와 Kafka 처리기가 뜨지 않는다")
    @Test
    fun relayAndListenerAreOffByDefault() {
        // given
        val relayType = ArchiveOutboxRelay::class.java
        val listenerType = ArchiveMetaKafkaListener::class.java

        // when
        val relays = applicationContext.getBeanNamesForType(relayType)
        val listeners = applicationContext.getBeanNamesForType(listenerType)

        // then
        assertEquals(0, relays.size)
        assertEquals(0, listeners.size)
    }

    private fun change(
        version: Long,
        title: String,
        type: String = "CREATED",
    ): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = UUID.randomUUID().toString(),
            changeType = type,
            targetType = "ARTICLE",
            targetId = targetId,
            version = version,
            occurredAt = "2026-12-08T10:00:00+09:00",
            snapshot = ArchiveChangeSnapshot(title, "요약", listOf("여행", "맛집"), "travel", "mustEat", true),
        )

    private fun deletion(version: Long): ArchiveChangeMessage =
        change(version, "", "DELETED").copy(snapshot = null)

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

    private fun rowCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_meta_projection", Int::class.java)!!

    private fun consumedCount(eventId: String): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from consumed_event where consumer_name = ? and event_id = ?",
            Int::class.java,
            ArchiveMetaProjectionService.CONSUMER,
            eventId,
        )!!

    private fun row(): Row =
        jdbcTemplate.queryForObject(
            "select version, deleted, title, summary, tags, archive_group, archive_sub_menu, members_only " +
                "from archive_meta_projection where target_type = 'ARTICLE' and target_id = ?",
            { rs, _ ->
                Row(
                    version = rs.getLong(1),
                    deleted = rs.getBoolean(2),
                    title = rs.getString(3),
                    summary = rs.getString(4),
                    tags = rs.getString(5),
                    group = rs.getString(6),
                    subMenu = rs.getString(7),
                    membersOnly = rs.getBoolean(8),
                )
            },
            targetId,
        )!!

    private data class Row(
        val version: Long,
        val deleted: Boolean,
        val title: String,
        val summary: String?,
        val tags: String,
        val group: String,
        val subMenu: String?,
        val membersOnly: Boolean,
    )

    companion object {
        private const val TARGET_BASE = 5_000_000L
        private const val CONCURRENT_ROUNDS = 20
        private const val WAIT_SECONDS = 20L
        private const val TARGET_RANGE = 1_000_000L
    }
}
