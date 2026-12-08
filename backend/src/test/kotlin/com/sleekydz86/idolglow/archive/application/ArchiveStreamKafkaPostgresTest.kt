package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowAdminUseCase
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleSectionCommand
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleDraft
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleSectionDraft
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssue
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.idolglowissue.domain.IssueCategory
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.DockerClientFactory
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.kafka.KafkaContainer
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random

@DisplayName("아카이브 변경의 Kafka 전달 (Postgres + Kafka)")
class ArchiveStreamKafkaPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var archiveOutboxRelay: ArchiveOutboxRelay

    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    @Autowired private lateinit var idolglowIssueRepository: IdolGlowIssueRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private val token = "ks" + UUID.randomUUID().toString().take(8)

    private val issueSlug = "vol-${VOLUME_BASE + Random.nextInt(VOLUME_RANGE)}-$token"

    @BeforeEach
    fun setUp() {
        clean()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
    }

    @AfterEach
    fun tearDown() {
        resumeKafka()
        transactionTemplate.executeWithoutResult {
            idolglowIssueRepository.findBySlug(issueSlug)?.let(idolglowIssueRepository::delete)
        }
        clean()
        jdbcTemplate.execute("drop table if exists shedlock")
        SecurityContextHolder.clearContext()
    }

    @DisplayName("학교를 등록하고 고치고 지우면 Kafka 를 거쳐 조회용 메타가 만들어지고 고쳐지고 삭제 표시가 된다")
    @Test
    fun deliversSchoolLifecycleToProjection() {
        // given
        val input = ArchiveSchoolFixtures.input().copy(name = "한빛 😀 日本語 中文")

        // when
        val schoolId = archiveSchoolAdminService.createSchool(input).id
        val sentCreated = archiveOutboxRelay.relayOnce()
        val created = awaitProjection(schoolId, version = 1)
        archiveSchoolAdminService.updateSchool(schoolId, input.copy(name = "새빛예술학교"))
        val sentUpdated = archiveOutboxRelay.relayOnce()
        val updated = awaitProjection(schoolId, version = 2)
        archiveSchoolAdminService.deleteSchool(schoolId)
        val sentDeleted = archiveOutboxRelay.relayOnce()
        val deleted = awaitProjection(schoolId, version = 3)

        // then
        assertEquals(listOf(1, 1, 1), listOf(sentCreated, sentUpdated, sentDeleted))
        assertEquals(Projection(1, false, "한빛 😀 日本語 中文", "glow", "schoolList"), created)
        assertEquals(Projection(2, false, "새빛예술학교", "glow", "schoolList"), updated)
        assertEquals(Projection(3, true, "새빛예술학교", "glow", "schoolList"), deleted)
        assertEquals(0, unsentCount())
        assertEquals(0, deadLetterCount())
    }

    @DisplayName("글을 분류하고 제목을 고치고 아카이브에서 빼면 Kafka 를 거쳐 조회용 메타에 차례로 반영된다")
    @Test
    fun deliversArticleLifecycleToProjection() {
        // given
        val articleId = seedArticle()
        val command = ArchiveClassificationCommand("travel", "mustEat", true)

        // when
        classificationService.classify(issueSlug, slug(articleId), command)
        val sentClassified = archiveOutboxRelay.relayOnce()
        val classified = awaitProjection(articleId, version = 1, targetType = "ARTICLE")
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(articleId), articleCommand("$token 새 제목 😀 日本語 中文"))
        val sentUpdated = archiveOutboxRelay.relayOnce()
        val updated = awaitProjection(articleId, version = 2, targetType = "ARTICLE")
        classificationService.remove(issueSlug, slug(articleId))
        val sentRemoved = archiveOutboxRelay.relayOnce()
        val removed = awaitProjection(articleId, version = 3, targetType = "ARTICLE")

        // then
        assertEquals(listOf(1, 1, 1), listOf(sentClassified, sentUpdated, sentRemoved))
        assertEquals(Projection(1, false, "$token 제목", "travel", "mustEat"), classified)
        assertEquals(Projection(2, false, "$token 새 제목 😀 日本語 中文", "travel", "mustEat"), updated)
        assertEquals(Projection(3, true, "$token 새 제목 😀 日本語 中文", "travel", "mustEat"), removed)
        assertEquals(
            ArticleMeta("요약", """["트렌드"]""", true),
            jdbcTemplate.queryForObject(
                "select summary, tags, members_only from archive_meta_projection " +
                    "where target_type = 'ARTICLE' and target_id = ?",
                { rs, _ -> ArticleMeta(rs.getString(1), rs.getString(2), rs.getBoolean(3)) },
                articleId,
            ),
        )
        assertEquals(0, count("select count(*) from archive_outbox where payload like ?", "%$BODY_MARK%"))
        assertEquals(0, unsentCount())
        assertEquals(0, deadLetterCount())
    }

    @DisplayName("V6 정리는 보낸 지 7일이 지난 변경 기록만 지우고 보내지 못한 기록은 오래돼도 남긴다")
    @Test
    fun cleanupRemovesOnlyOldSentRows() {
        // given
        jdbcTemplate.execute(SHEDLOCK_DDL)
        val old = sentOutboxId("오래전에 보낸 학교")
        val recent = sentOutboxId("엿새 전에 보낸 학교")
        val unsent = sentOutboxId("보내지 못한 학교")
        jdbcTemplate.update("update archive_outbox set sent_at = now() - interval '8 days' where id = ?", old)
        jdbcTemplate.update("update archive_outbox set sent_at = now() - interval '6 days' where id = ?", recent)
        jdbcTemplate.update(
            "update archive_outbox set sent_at = null, created_at = now() - interval '30 days' where id = ?",
            unsent,
        )

        // when
        archiveOutboxRelay.cleanup()

        // then
        assertEquals(
            listOf(recent, unsent),
            jdbcTemplate.queryForList("select id from archive_outbox order by id", Long::class.java),
        )
    }

    @DisplayName("O1 Kafka 가 내려가 있어도 등록은 성공하고 변경 기록은 남았다가 다시 올라오면 전달된다")
    @Test
    fun keepsChangesWhileKafkaIsDown() {
        // given
        pauseKafka()

        // when
        val schoolId = archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input()).id
        val sentWhileDown = archiveOutboxRelay.relayOnce()
        val unsentWhileDown = unsentCount()
        resumeKafka()
        val sentAfter = relayUntilSent()

        // then
        assertEquals(0, sentWhileDown)
        assertEquals(1, unsentWhileDown)
        assertEquals(1, sentAfter)
        assertEquals(1L, awaitProjection(schoolId, version = 1)?.version)
        assertEquals(0, unsentCount())
    }

    @DisplayName("P3 보낸 표시를 남기기 전에 멈춰 같은 변경이 다시 가도 조회용 메타는 한 번 받은 것과 같다")
    @Test
    fun resendIsAppliedOnce() {
        // given
        val schoolId = archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input()).id
        archiveOutboxRelay.relayOnce()
        awaitProjection(schoolId, version = 1)
        val eventId = jdbcTemplate.queryForObject("select event_id from archive_outbox", String::class.java)!!
        jdbcTemplate.update("update archive_outbox set sent_at = null")

        // when
        val resent = archiveOutboxRelay.relayOnce()
        archiveSchoolAdminService.updateSchool(schoolId, ArchiveSchoolFixtures.input().copy(name = "새빛예술학교"))
        archiveOutboxRelay.relayOnce()
        val latest = awaitProjection(schoolId, version = 2)

        // then
        assertEquals(1, resent)
        assertEquals(Projection(2, false, "새빛예술학교", "glow", "schoolList"), latest)
        assertEquals(1, consumedCount(eventId))
        assertEquals(1, projectionCount())
        assertEquals(0, deadLetterCount())
    }

    @DisplayName("P5 처리하지 못한 변경은 실패 목록에 남고 그 뒤의 변경은 반영되며 다시 처리가 또 실패하면 안 됨으로 남는다")
    @Test
    fun failedChangeGoesToDeadLetterAndNextIsApplied() {
        // given
        val broken = message(targetType = "COURSE", targetId = BROKEN_TARGET)
        val healthy = message(targetType = "SCHOOL", targetId = HEALTHY_TARGET)

        // when
        send(broken)
        send(healthy)
        val deadLetter = awaitDeadLetter(broken.eventId)
        val projected = awaitProjection(HEALTHY_TARGET, version = 1)
        val reprocess = assertThrows<CustomException> { archiveDeadLetterService.reprocess(deadLetter.id) }

        // then
        assertEquals(ArchiveMetaProjectionService.CONSUMER, deadLetter.consumerName)
        assertEquals("java.lang.IllegalArgumentException", deadLetter.errorType)
        assertEquals(Projection(1, false, "직접 보낸 변경", "news", null), projected)
        assertEquals("ARCHIVE_DEAD_LETTER_REPROCESS_FAILED", reprocess.getExceptionType().errorCode)
        assertNull(archiveDeadLetterService.list(pendingOnly = false).single().reprocessedAt)
        assertEquals(1, deadLetterCount())
        assertEquals(1, projectionCount())
    }

    @DisplayName("P6 실패 목록 저장이 한동안 실패해도 변경을 버리지 않고 저장이 되살아나면 실패 목록에 남긴다")
    @Test
    fun deadLetterSurvivesStoreOutage() {
        // given
        val broken = message(targetType = "COURSE", targetId = BROKEN_TARGET)
        jdbcTemplate.execute("alter table archive_dead_letter rename to archive_dead_letter_off")

        // when
        send(broken)
        Thread.sleep(OUTAGE_MILLIS)
        jdbcTemplate.execute("alter table archive_dead_letter_off rename to archive_dead_letter")
        val deadLetter = awaitDeadLetter(broken.eventId)

        // then
        assertEquals(ArchiveMetaProjectionService.CONSUMER, deadLetter.consumerName)
        assertEquals(1, deadLetterCount())
        assertEquals(0, projectionCount())
    }

    @DisplayName("다른 인스턴스가 아카이브 중계 잠금을 잡고 있으면 건너뛰고 공연 정보의 잠금에는 막히지 않는다")
    @Test
    fun relayUsesItsOwnLock() {
        // given
        jdbcTemplate.execute(SHEDLOCK_DDL)
        archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input())
        hold(ARCHIVE_LOCK)

        // when
        archiveOutboxRelay.relayScheduled()
        val unsentWhileLocked = unsentCount()
        jdbcTemplate.update(
            "update shedlock set lock_until = timezone('utc', current_timestamp) where name = ?",
            ARCHIVE_LOCK,
        )
        hold(EVENT_LOCK)
        archiveOutboxRelay.relayScheduled()

        // then
        assertEquals(1, unsentWhileLocked)
        assertEquals(0, unsentCount())
    }

    private fun sentOutboxId(schoolName: String): Long {
        val schoolId = archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input().copy(name = schoolName)).id
        archiveOutboxRelay.relayOnce()
        awaitProjection(schoolId, version = 1)
        return jdbcTemplate.queryForObject(
            "select id from archive_outbox where target_type = 'SCHOOL' and target_id = ?",
            Long::class.java,
            schoolId,
        )!!
    }

    private fun clean() {
        jdbcTemplate.execute("alter table if exists archive_dead_letter_off rename to archive_dead_letter")
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from consumed_event where consumer_name like 'archive-%'")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    private fun hold(lockName: String) {
        jdbcTemplate.update(
            "insert into shedlock (name, lock_until, locked_at, locked_by) " +
                "values (?, timezone('utc', current_timestamp) + interval '1 minute', " +
                "timezone('utc', current_timestamp), ?)",
            lockName,
            "other-instance",
        )
    }

    private fun send(message: ArchiveChangeMessage) {
        kafkaTemplate
            .send(TOPIC, message.messageKey(), objectMapper.writeValueAsString(message))
            .get(SEND_SECONDS, TimeUnit.SECONDS)
    }

    private fun message(
        targetType: String,
        targetId: Long,
    ): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = UUID.randomUUID().toString(),
            changeType = "CREATED",
            targetType = targetType,
            targetId = targetId,
            version = 1,
            occurredAt = "2026-12-08T10:00:00+09:00",
            snapshot = ArchiveChangeSnapshot("직접 보낸 변경", "요약", listOf("여행"), "news", null, false),
        )

    private fun relayUntilSent(): Int {
        val deadline = Instant.now().plus(WAIT)
        var sent = archiveOutboxRelay.relayOnce()
        while (sent == 0 && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            sent = archiveOutboxRelay.relayOnce()
        }
        return sent
    }

    private fun awaitProjection(
        targetId: Long,
        version: Long,
        targetType: String = "SCHOOL",
    ): Projection? {
        val deadline = Instant.now().plus(WAIT)
        var found = projection(targetType, targetId)
        while (found?.version != version && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            found = projection(targetType, targetId)
        }
        return found
    }

    private fun awaitDeadLetter(eventId: String): ArchiveDeadLetterView {
        val deadline = Instant.now().plus(WAIT)
        var found = archiveDeadLetterService.list(pendingOnly = true).firstOrNull { it.eventId == eventId }
        while (found == null && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            found = archiveDeadLetterService.list(pendingOnly = true).firstOrNull { it.eventId == eventId }
        }
        return requireNotNull(found) { "실패 목록에 남지 않았습니다. eventId=$eventId" }
    }

    private fun projection(
        targetType: String,
        targetId: Long,
    ): Projection? =
        jdbcTemplate
            .query(
                "select version, deleted, title, archive_group, archive_sub_menu " +
                    "from archive_meta_projection where target_type = ? and target_id = ?",
                { rs, _ ->
                    Projection(rs.getLong(1), rs.getBoolean(2), rs.getString(3), rs.getString(4), rs.getString(5))
                },
                targetType,
                targetId,
            ).firstOrNull()

    private fun slug(articleId: Long): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, articleId)!!

    private fun articleCommand(title: String): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = title,
            kicker = "부제",
            summary = "요약",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            tags = listOf("트렌드"),
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = listOf(UpsertIdolGlowArticleSectionCommand(heading = null, body = BODY_MARK, note = null)),
        )

    private fun seedArticle(): Long =
        transactionTemplate.execute {
            val issue =
                IdolGlowIssue.create(
                    slug = issueSlug,
                    volume = VOLUME_BASE + Random.nextInt(VOLUME_RANGE),
                    issueDate = LocalDate.of(2001, 6, 1),
                    coverImageUrl = "https://example.com/cover.jpg",
                    teaser = "$token 소개 문구",
                )
            issue.addArticle(IdolGlowArticle.create(issue, "$token-article", draft()))
            idolglowIssueRepository.save(issue).articles.first().id
        }!!

    private fun draft(): IdolGlowArticleDraft =
        IdolGlowArticleDraft(
            title = "$token 제목",
            kicker = "부제",
            summary = "요약",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            highlightQuote = null,
            sections = listOf(IdolGlowArticleSectionDraft(heading = null, body = BODY_MARK, note = null)),
            galleryImageUrls = listOf("https://example.com/hero.jpg"),
            tags = listOf("트렌드"),
        )

    private fun unsentCount(): Int = count("select count(*) from archive_outbox where sent_at is null")

    private fun deadLetterCount(): Int = count("select count(*) from archive_dead_letter")

    private fun projectionCount(): Int = count("select count(*) from archive_meta_projection")

    private fun consumedCount(eventId: String): Int =
        count("select count(*) from consumed_event where event_id = ?", eventId)

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    private fun pauseKafka() {
        DockerClientFactory
            .instance()
            .client()
            .pauseContainerCmd(kafka.containerId)
            .exec()
        paused = true
    }

    private fun resumeKafka() {
        if (!paused) return
        DockerClientFactory
            .instance()
            .client()
            .unpauseContainerCmd(kafka.containerId)
            .exec()
        paused = false
    }

    private data class ArticleMeta(
        val summary: String?,
        val tags: String,
        val membersOnly: Boolean,
    )

    private data class Projection(
        val version: Long,
        val deleted: Boolean,
        val title: String,
        val group: String,
        val subMenu: String?,
    )

    companion object {
        private const val TOPIC: String = "archive-meta.changed.test"
        private const val ARCHIVE_LOCK: String = "archiveOutboxRelay"
        private const val EVENT_LOCK: String = "eventOutboxRelay"
        private const val BROKEN_TARGET: Long = 7_000_001
        private const val HEALTHY_TARGET: Long = 7_000_002
        private const val SEND_SECONDS: Long = 10
        private const val VOLUME_BASE = 500_000
        private const val VOLUME_RANGE = 200_000
        private const val BODY_MARK = "회원전용본문표식"
        private const val SHEDLOCK_DDL: String =
            "create table if not exists shedlock (name varchar(64) not null primary key, " +
                "lock_until timestamp(6) not null, locked_at timestamp(6) not null, locked_by varchar(255) not null)"
        private const val POLL_MILLIS: Long = 500
        private const val OUTAGE_MILLIS: Long = 15_000
        private val WAIT: Duration = Duration.ofSeconds(60)
        private var paused: Boolean = false

        @JvmStatic
        val kafka: KafkaContainer = KafkaContainer("apache/kafka:3.9.1").apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun kafkaProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers)
            registry.add("spring.kafka.consumer.auto-offset-reset") { "earliest" }
            registry.add("spring.kafka.producer.properties.max.block.ms") { "3000" }
            registry.add("spring.kafka.producer.properties.request.timeout.ms") { "2000" }
            registry.add("spring.kafka.producer.properties.delivery.timeout.ms") { "3000" }
            registry.add("app.archive.stream.enabled") { "true" }
            registry.add("app.archive.stream.topic") { TOPIC }
            registry.add("app.archive.stream.send-timeout-seconds") { "4" }
            registry.add("app.archive.stream.dead-letter-topic") { "archive-meta.changed.test-dlt" }
            registry.add("app.archive.stream.retry-interval-ms") { "500" }
            registry.add("app.archive.stream.relay-interval-ms") { "3600000" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "create" }
        }
    }
}
