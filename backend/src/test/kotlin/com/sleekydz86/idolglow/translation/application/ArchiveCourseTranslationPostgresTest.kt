package com.sleekydz86.idolglow.translation.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.dto.LookupStatus
import com.sleekydz86.idolglow.translation.application.dto.TranslationLookupResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationTarget
import com.sleekydz86.idolglow.translation.application.port.out.ContentTranslationPort
import com.sleekydz86.idolglow.translation.application.port.out.EngineRequest
import com.sleekydz86.idolglow.translation.application.port.out.EngineResponse
import com.sleekydz86.idolglow.translation.application.port.out.JudgeRequest
import com.sleekydz86.idolglow.translation.application.port.out.TranslationEnginePort
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.ContentTranslation
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import com.sleekydz86.idolglow.translation.domain.TranslationStatus
import com.sleekydz86.idolglow.translation.infrastructure.ContentTranslationJpaRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID

@DisplayName("추천 강좌 상세 번역 (Postgres)")
class ArchiveCourseTranslationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var sourcePort: TranslationSourcePort

    @Autowired private lateinit var scanService: TranslationScanService

    @Autowired private lateinit var queryService: TranslationQueryService

    @Autowired private lateinit var txService: TranslationTxService

    @Autowired private lateinit var adminService: TranslationAdminService

    @Autowired private lateinit var contentTranslationPort: ContentTranslationPort

    @Autowired private lateinit var translationRepository: ContentTranslationJpaRepository

    @Autowired private lateinit var userRepository: UserJpaRepository

    @Autowired private lateinit var props: TranslationProperties

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private val asAdmin = user("1").roles("ADMIN")

    private val today: LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    private val engine = CourseEngine()

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        translationRepository.deleteAllInBatch()
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        translationRepository.deleteAllInBatch()
        fixture.cleanup()
    }

    @DisplayName("강좌 원문은 시간·장소·준비물·소개와 목록 줄마다 항목을 두고 수강료와 정원은 넣지 않는다")
    @Test
    fun sourceHasTextFieldsOnly() {
        // given
        val article = courseArticle(today, course("서울 성수동 😀 日本語 中文"))

        // when
        val source = sourcePort.load(TranslationContentType.ARCHIVE_COURSE, article.key)

        // then
        assertEquals(
            setOf(
                "time", "place", "supplies", "intro", "week.1", "week.2",
                "caution.1", "tip.1", "faq.1.q", "faq.1.a",
            ),
            source?.fields?.keys,
        )
        assertEquals("서울 성수동 😀 日本語 中文", source?.fields?.get("place"))
        assertEquals("2주차 응용", source?.fields?.get("week.2"))
        assertEquals("아니요", source?.fields?.get("faq.1.a"))
        assertFalse(source!!.fields.values.any { it.contains("60000") || it.contains("12명") })
        assertTrue(source.publicVisible)
    }

    @DisplayName("발행 전 호의 강좌는 공개 원문이 아니고 없는 글과 모양이 틀린 열쇠는 원문이 없으며 훑기는 공개 강좌만 번역 대기에 올린다")
    @Test
    fun onlyPublishedCourseIsQueued() {
        // given
        val published = courseArticle(today, course("서울 성수동"))
        val scheduled = courseArticle(today.plusMonths(1), course("부산 해운대"))

        // when
        val scheduledSource = sourcePort.load(TranslationContentType.ARCHIVE_COURSE, scheduled.key)
        val missing = sourcePort.load(TranslationContentType.ARCHIVE_COURSE, "${published.issueSlug}/nope")
        val malformed = sourcePort.load(TranslationContentType.ARCHIVE_COURSE, "no-slash")
        scanService.scan()

        // then
        assertFalse(scheduledSource!!.publicVisible)
        assertNull(missing)
        assertNull(malformed)
        assertEquals(3, rows(published.key).size)
        assertEquals(0, rows(scheduled.key).size)
    }

    @DisplayName("기계 번역한 강좌는 검수 전에는 내주지 않고 승인하면 내주며 원문을 고치면 바로 감추고 다시 번역 대기로 돌린다")
    @Test
    fun reviewedTranslationIsServedUntilSourceChanges() {
        // given
        val article = courseArticle(today, course("서울 성수동 스튜디오"))
        scanService.scan()
        translateEnglish(article.key)
        val inReview = row(article.key, "en")
        val beforeApproval = lookup(article.key)
        authenticate(admin())
        adminService.approve(inReview.id)
        val approved = lookup(article.key)

        // when
        putCourse(article, course("서울 망원동 스튜디오"))
        val afterEdit = lookup(article.key)
        scanService.scan()
        val requeued = row(article.key, "en")

        // then
        assertEquals(TranslationStatus.REVIEW, inReview.status)
        assertNotEquals(LookupStatus.TRANSLATED, beforeApproval.status)
        assertTrue(beforeApproval.fields.isEmpty())
        assertEquals(LookupStatus.TRANSLATED, approved.status)
        assertEquals("Seoul studio", approved.fields["place"])
        assertEquals("Every Saturday 10:00~12:00", approved.fields["time"])
        assertEquals("No", approved.fields["faq.1.a"])
        assertTrue(afterEdit.fields.isEmpty())
        assertEquals(TranslationStatus.PENDING, requeued.status)
        assertNull(requeued.fieldsJson)
    }

    @DisplayName("강좌 상세를 지우면 승인된 번역이 있어도 조회에서 내주지 않는다")
    @Test
    fun removedCourseIsNotServed() {
        // given
        val article = courseArticle(today, course("서울 성수동 스튜디오"))
        scanService.scan()
        translateEnglish(article.key)
        authenticate(admin())
        adminService.approve(row(article.key, "en").id)

        // when
        mockMvc.perform(delete(coursePath(article)).with(asAdmin)).andExpect(status().isNoContent)
        val shown = lookup(article.key)

        // then
        assertEquals(LookupStatus.ORIGINAL, shown.status)
        assertTrue(shown.fields.isEmpty())
    }

    private fun courseArticle(
        issueDate: LocalDate,
        body: Map<String, Any>,
    ): GlowFeedFixture.FeedArticle {
        val article = fixture.article(issueDate, "${fixture.token} 강좌 글")
        mockMvc
            .perform(
                put(archivePath(article))
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"group":"glow","subMenu":"glowRecommendedCourse"}"""),
            ).andExpect(status().isOk)
        putCourse(article, body)
        return article
    }

    private fun putCourse(
        article: GlowFeedFixture.FeedArticle,
        body: Map<String, Any>,
    ) {
        mockMvc
            .perform(
                put(coursePath(article))
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(body)),
            ).andExpect(status().isOk)
    }

    private fun course(place: String): Map<String, Any> =
        mapOf(
            "fee" to 60000,
            "capacity" to "12명",
            "classTime" to "매주 토요일 10:00~12:00",
            "place" to place,
            "supplies" to "편한 운동화",
            "intro" to "## 소개\n기본기를 배우는 과정입니다.",
            "weeks" to listOf("1주차 기본기", "2주차 응용"),
            "cautions" to listOf("수업 전에 도착해 주세요."),
            "tips" to listOf("물을 챙기세요."),
            "faqs" to listOf(mapOf("question" to "주차가 되나요?", "answer" to "아니요")),
        )

    private fun archivePath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    private fun coursePath(article: GlowFeedFixture.FeedArticle): String = "${archivePath(article)}/course"

    private fun translateEnglish(key: String) {
        val worker = TranslationWorkerService(contentTranslationPort, txService, engine, props)
        repeat(WORKER_ROUNDS) {
            if (row(key, "en").status != TranslationStatus.PENDING) return
            worker.runOnce()
        }
    }

    private fun lookup(key: String): TranslationLookupResult =
        queryService.lookup("en", listOf(TranslationTarget(TranslationContentType.ARCHIVE_COURSE, key))).single()

    private fun rows(key: String): List<ContentTranslation> =
        contentTranslationPort.findByTarget(TranslationContentType.ARCHIVE_COURSE, key)

    private fun row(
        key: String,
        locale: String,
    ): ContentTranslation = rows(key).single { it.locale == locale }

    private fun admin(): User {
        val token = UUID.randomUUID().toString().replace("-", "").take(TOKEN_LENGTH)
        return userRepository.save(User.of("ct$token@test.com", "c$token", UserRole.ADMIN))
    }

    private fun authenticate(actor: User) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                actor.id.toString(),
                "",
                listOf(SimpleGrantedAuthority("ROLE_${actor.role.name}")),
            )
    }

    companion object {
        private const val WORKER_ROUNDS = 20
        private const val TOKEN_LENGTH = 8
    }
}

private class CourseEngine : TranslationEnginePort {
    override fun available(): Boolean = true

    override fun translate(request: EngineRequest): EngineResponse? {
        if (request.locale != "en") return null
        return EngineResponse(request.fields.mapValues { ENGLISH[it.key] ?: OTHER_TEXT }, "fake")
    }

    override fun judge(request: JudgeRequest): Int? = JUDGE_SCORE

    companion object {
        private const val JUDGE_SCORE = 5
        private const val OTHER_TEXT = "Translated text"
        private val ENGLISH =
            mapOf(
                "time" to "Every Saturday 10:00~12:00",
                "place" to "Seoul studio",
                "supplies" to "Comfortable sneakers",
                "intro" to "## Intro\nA course to learn the basics.",
                "week.1" to "Week 1 basics",
                "week.2" to "Week 2 practice",
                "caution.1" to "Please arrive before class.",
                "tip.1" to "Bring water.",
                "faq.1.q" to "Is parking available?",
                "faq.1.a" to "No",
            )
    }
}
