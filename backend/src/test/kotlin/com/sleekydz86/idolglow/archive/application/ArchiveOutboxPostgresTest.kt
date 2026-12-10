package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

@DisplayName("아카이브 변경 기록 (Postgres)")
class ArchiveOutboxPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var archiveOutboxRecorder: ArchiveOutboxRecorder

    @Autowired private lateinit var idolglowIssueRepository: IdolGlowIssueRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private val token = "ob" + UUID.randomUUID().toString().take(8)

    private val issueSlug = "vol-${VOLUME_BASE + Random.nextInt(VOLUME_RANGE)}-$token"

    private var articleId: Long = 0

    @BeforeEach
    fun setUp() {
        clean()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        articleId = seedArticle()
    }

    @AfterEach
    fun tearDown() {
        transactionTemplate.executeWithoutResult {
            idolglowIssueRepository.findBySlug(issueSlug)?.let(idolglowIssueRepository::delete)
        }
        clean()
        SecurityContextHolder.clearContext()
    }

    @DisplayName("글을 분류하고 고치고 빼면 변경 기록이 등록 1, 수정 2, 삭제 3 으로 하나씩 남는다")
    @Test
    fun recordsArticleLifecycle() {
        // given
        val first = ArchiveClassificationCommand("travel", "mustEat", false)
        val second = ArchiveClassificationCommand("glow", "academy", true)

        // when
        classificationService.classify(issueSlug, slug(), first)
        classificationService.classify(issueSlug, slug(), second)
        classificationService.remove(issueSlug, slug())

        // then
        val records = records("ARTICLE", articleId)
        assertEquals(LIFECYCLE, records.map { it.changeType to it.version })
        assertEquals(
            ArchiveChangeSnapshot("$token 제목", "요약", listOf("트렌드"), "travel", "mustEat", false),
            records[0].message.snapshot,
        )
        assertEquals(
            ArchiveChangeSnapshot("$token 제목", "요약", listOf("트렌드"), "glow", "academy", true),
            records[1].message.snapshot,
        )
        assertNull(records[2].message.snapshot)
        assertEquals(listOf("ARTICLE:$articleId"), records.map { it.message.messageKey() }.distinct())
        assertEquals(3, records.map { it.message.eventId }.distinct().size)
    }

    @DisplayName("V5 같은 분류를 다시 보내면 버전이 그대로이고 변경 기록이 더 남지 않는다")
    @Test
    fun sameClassificationLeavesNoRecord() {
        // given
        val command = ArchiveClassificationCommand("news", null, false)
        classificationService.classify(issueSlug, slug(), command)

        // when
        classificationService.classify(issueSlug, slug(), command)

        // then
        assertEquals(listOf(1L), records("ARTICLE", articleId).map { it.version })
        assertEquals(1L, articleVersion())
    }

    @DisplayName("V4 아카이브 글이 아닌 기사를 고치거나 지우면 변경 기록이 남지 않는다")
    @Test
    fun plainArticleLeavesNoRecord() {
        // given
        val command = articleCommand(title = "$token 새 제목")

        // when
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), command)
        val versionAfterUpdate = articleVersion()
        idolGlowAdminUseCase.deleteArticle(issueSlug, slug())

        // then
        assertEquals(0L, versionAfterUpdate)
        assertEquals(0, outboxCount())
    }

    @DisplayName("V7 아카이브 글의 제목·요약·태그·본문 중 하나만 고쳐도 수정으로 남고 같은 내용을 다시 저장하면 남지 않는다")
    @Test
    fun recordsMetaAndBodyChanges() {
        // given
        classificationService.classify(issueSlug, slug(), ArchiveClassificationCommand("news", null, false))

        // when
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(body = "본문만 바꿈"))
        val afterBodyOnly = records("ARTICLE", articleId).size
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(body = "본문만 바꿈"))
        val afterSameBody = records("ARTICLE", articleId).size
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(title = "$token 새 제목", body = "본문만 바꿈"))
        idolGlowAdminUseCase.updateArticle(
            issueSlug,
            slug(),
            articleCommand(title = "$token 새 제목", summary = "새 요약", body = "본문만 바꿈"),
        )
        idolGlowAdminUseCase.updateArticle(
            issueSlug,
            slug(),
            articleCommand(title = "$token 새 제목", summary = "새 요약", tags = listOf("여행", "맛집"), body = "본문만 바꿈"),
        )

        // then
        val records = records("ARTICLE", articleId)
        assertEquals(2, afterBodyOnly)
        assertEquals(2, afterSameBody)
        assertEquals(
            listOf("CREATED" to 1L, "UPDATED" to 2L, "UPDATED" to 3L, "UPDATED" to 4L, "UPDATED" to 5L),
            records.map { it.changeType to it.version },
        )
        assertEquals("$token 새 제목", records[2].message.snapshot?.title)
        assertEquals("새 요약", records[3].message.snapshot?.summary)
        assertEquals(listOf("여행", "맛집"), records[4].message.snapshot?.tags)
        assertEquals(5L, articleVersion())
    }

    @DisplayName("V7 아카이브 글의 대표 그림·부제·글쓴이·갤러리 중 하나만 고쳐도 수정으로 남고 같은 내용을 다시 저장하면 남지 않는다")
    @Test
    fun recordsPresentationChanges() {
        // given
        classificationService.classify(issueSlug, slug(), ArchiveClassificationCommand("news", null, false))
        val looks =
            listOf(
                ArticleLook(heroImageUrl = "https://example.com/hero-2.jpg"),
                ArticleLook(heroImageUrl = "https://example.com/hero-2.jpg", kicker = "새 부제"),
                ArticleLook(heroImageUrl = "https://example.com/hero-2.jpg", kicker = "새 부제", authorName = "새 기자"),
                ArticleLook(
                    heroImageUrl = "https://example.com/hero-2.jpg",
                    kicker = "새 부제",
                    authorName = "새 기자",
                    galleryImageUrls = listOf("https://example.com/hero.jpg", "https://example.com/g-2.jpg"),
                ),
            )

        // when
        looks.forEach { idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(look = it)) }
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(look = looks.last()))

        // then
        assertEquals(
            listOf("CREATED" to 1L, "UPDATED" to 2L, "UPDATED" to 3L, "UPDATED" to 4L, "UPDATED" to 5L),
            records("ARTICLE", articleId).map { it.changeType to it.version },
        )
        assertEquals(5L, articleVersion())
    }

    @DisplayName("V3 회원 전용 글의 변경 기록에 본문이 없다")
    @Test
    fun membersOnlyRecordHasNoBody() {
        // given
        val command = ArchiveClassificationCommand("travel", "travelLodging", true)

        // when
        classificationService.classify(issueSlug, slug(), command)
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), articleCommand(title = "$token 새 제목", body = BODY_MARK))

        // then
        val payloads = records("ARTICLE", articleId).map { it.payload }
        assertEquals(2, payloads.size)
        assertFalse(payloads.any { it.contains(BODY_MARK) || it.contains(SEED_BODY_MARK) })
    }

    @DisplayName("아카이브 글을 지우면 삭제로 남는다")
    @Test
    fun deletingArchivedArticleRecordsDeletion() {
        // given
        classificationService.classify(issueSlug, slug(), ArchiveClassificationCommand("news", null, false))

        // when
        idolGlowAdminUseCase.deleteArticle(issueSlug, slug())

        // then
        val records = records("ARTICLE", articleId)
        assertEquals(listOf("CREATED" to 1L, "DELETED" to 2L), records.map { it.changeType to it.version })
        assertNull(records[1].message.snapshot)
        assertEquals(0, count("select count(*) from idolglow_articles where id = ?", articleId))
    }

    @DisplayName("호를 지우면 그 호의 아카이브 글이 삭제로 남는다")
    @Test
    fun deletingIssueRecordsDeletionOfArchivedArticles() {
        // given
        classificationService.classify(issueSlug, slug(), ArchiveClassificationCommand("news", null, false))

        // when
        idolGlowAdminUseCase.deleteIssue(issueSlug)

        // then
        assertEquals(
            listOf("CREATED" to 1L, "DELETED" to 2L),
            records("ARTICLE", articleId).map { it.changeType to it.version },
        )
        assertEquals(0, count("select count(*) from idolglow_articles where id = ?", articleId))
    }

    @DisplayName("V1 분류 저장이 되돌려지면 변경 기록도 남지 않는다")
    @Test
    fun rollsBackRecordWithClassification() {
        // given
        val command = ArchiveClassificationCommand("news", null, false)
        val slug = slug()

        // when
        assertThrows<IllegalStateException> {
            transactionTemplate.executeWithoutResult {
                classificationService.classify(issueSlug, slug, command)
                error("분류 저장 뒤 실패")
            }
        }

        // then
        assertEquals(0L, articleVersion())
        assertEquals(0, outboxCount())
    }

    @DisplayName("학교를 등록하고 고치고 지우면 변경 기록이 등록 1, 수정 2, 삭제 3 으로 하나씩 남는다")
    @Test
    fun recordsSchoolLifecycle() {
        // given
        val input = ArchiveSchoolFixtures.input()

        // when
        val schoolId = archiveSchoolAdminService.createSchool(input).id
        archiveSchoolAdminService.updateSchool(schoolId, input)
        archiveSchoolAdminService.updateSchool(schoolId, input.copy(name = "새빛예술학교"))
        archiveSchoolAdminService.deleteSchool(schoolId)

        // then
        val records = records("SCHOOL", schoolId)
        assertEquals(LIFECYCLE, records.map { it.changeType to it.version })
        assertEquals(
            ArchiveChangeSnapshot("한빛예술학교 정규 과정", null, emptyList(), "glow", "schoolList", false),
            records[0].message.snapshot,
        )
        assertEquals("새빛예술학교", records[1].message.snapshot?.title)
        assertNull(records[2].message.snapshot)
        assertEquals(listOf("SCHOOL:$schoolId"), records.map { it.message.messageKey() }.distinct())
    }

    @DisplayName("V1 학교 저장이 되돌려지면 학교와 변경 기록이 둘 다 남지 않는다")
    @Test
    fun rollsBackRecordWithSchool() {
        // given
        val input = ArchiveSchoolFixtures.input()

        // when
        assertThrows<IllegalStateException> {
            transactionTemplate.executeWithoutResult {
                archiveSchoolAdminService.createSchool(input)
                error("학교 저장 뒤 실패")
            }
        }

        // then
        assertEquals(0, count("select count(*) from archive_schools"))
        assertEquals(0, outboxCount())
    }

    @DisplayName("변경 기록은 대상을 바꾸는 트랜잭션 밖에서는 거부한다")
    @Test
    fun refusesRecordingOutsideTransaction() {
        // given
        val schoolId = 1L

        // when
        assertThrows<IllegalTransactionStateException> {
            archiveOutboxRecorder.recordSchool(schoolId, ArchiveChangeType.CREATED, 1, null)
        }

        // then
        assertEquals(0, outboxCount())
    }

    private fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    private fun slug(): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, articleId)!!

    private fun articleVersion(): Long =
        jdbcTemplate.queryForObject(
            "select archive_version from idolglow_articles where id = ?",
            Long::class.java,
            articleId,
        )!!

    private fun outboxCount(): Int = count("select count(*) from archive_outbox")

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    private fun records(
        targetType: String,
        targetId: Long,
    ): List<Recorded> =
        jdbcTemplate.query(
            "select change_type, version, payload, sent_at from archive_outbox " +
                "where target_type = ? and target_id = ? order by id",
            { rs, _ ->
                val payload = rs.getString("payload")
                assertNull(rs.getTimestamp("sent_at"))
                Recorded(
                    changeType = rs.getString("change_type"),
                    version = rs.getLong("version"),
                    payload = payload,
                    message = objectMapper.readValue(payload, ArchiveChangeMessage::class.java),
                )
            },
            targetType,
            targetId,
        )

    private fun articleCommand(
        title: String = "$token 제목",
        summary: String = "요약",
        tags: List<String> = listOf("트렌드"),
        body: String = SEED_BODY_MARK,
        look: ArticleLook = ArticleLook(),
    ): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = title,
            kicker = look.kicker,
            summary = summary,
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = look.heroImageUrl,
            cardImageUrl = "https://example.com/card.jpg",
            galleryImageUrls = look.galleryImageUrls,
            tags = tags,
            authorName = look.authorName,
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = listOf(UpsertIdolGlowArticleSectionCommand(heading = "소제목", body = body, note = null)),
        )

    private fun seedArticle(): Long =
        transactionTemplate.execute {
            val issue =
                IdolGlowIssue.create(
                    slug = issueSlug,
                    volume = VOLUME_BASE + Random.nextInt(VOLUME_RANGE),
                    issueDate = LocalDate.of(2001, 4, 1),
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
            sections = listOf(IdolGlowArticleSectionDraft(heading = "소제목", body = SEED_BODY_MARK, note = null)),
            galleryImageUrls = listOf("https://example.com/hero.jpg"),
            tags = listOf("트렌드"),
        )

    private data class ArticleLook(
        val kicker: String = "부제",
        val heroImageUrl: String = "https://example.com/hero.jpg",
        val authorName: String = "기자",
        val galleryImageUrls: List<String> = listOf("https://example.com/hero.jpg"),
    )

    private data class Recorded(
        val changeType: String,
        val version: Long,
        val payload: String,
        val message: ArchiveChangeMessage,
    )

    companion object {
        private val LIFECYCLE = listOf("CREATED" to 1L, "UPDATED" to 2L, "DELETED" to 3L)
        private const val VOLUME_BASE = 300_000
        private const val VOLUME_RANGE = 200_000
        private const val SEED_BODY_MARK = "처음본문표식 😀 日本語 中文"
        private const val BODY_MARK = "회원전용본문표식"
    }
}
