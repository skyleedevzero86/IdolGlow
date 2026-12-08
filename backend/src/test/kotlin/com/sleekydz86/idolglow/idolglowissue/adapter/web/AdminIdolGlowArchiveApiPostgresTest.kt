package com.sleekydz86.idolglow.idolglowissue.adapter.web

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
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

@DisplayName("관리자 기사 아카이브 분류 API")
class AdminIdolGlowArchiveApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var idolglowIssueRepository: IdolGlowIssueRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private val asAdmin = user("1").roles("ADMIN")

    private val asMember = user("2").roles("USER")

    private val token = "ar" + UUID.randomUUID().toString().take(8)

    private val issueSlug = "vol-${VOLUME_BASE + Random.nextInt(VOLUME_RANGE)}-$token"

    private val articleSlug = "$token-article"

    private var articleId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        articleId = seedArticle()
    }

    @AfterEach
    fun tearDown() {
        transactionTemplate.executeWithoutResult {
            idolglowIssueRepository.findBySlug(issueSlug)?.let(idolglowIssueRepository::delete)
        }
    }

    @DisplayName("분류 조회는 관리자만 할 수 있고 분류 전에는 빈 값을, 분류 뒤에는 정한 값을 준다")
    @Test
    fun findReturnsCurrentClassification() {
        // given
        val unknown = "/admin/issues/$issueSlug/articles/no-such-article/archive"

        // when
        val anonymous = mockMvc.perform(get(path()))
        val member = mockMvc.perform(get(path()).with(asMember))
        val before = mockMvc.perform(get(path()).with(asAdmin))
        mockMvc.perform(classify("""{"group":"glow","subMenu":"academy","membersOnly":true}""").with(asAdmin))
        val after = mockMvc.perform(get(path()).with(asAdmin))
        val missing = mockMvc.perform(get(unknown).with(asAdmin))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        before
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.articleId").value(articleId))
            .andExpect(jsonPath("$.group").isEmpty)
            .andExpect(jsonPath("$.subMenu").isEmpty)
            .andExpect(jsonPath("$.membersOnly").value(false))
            .andExpect(jsonPath("$.version").value(0))
        after
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.group").value("glow"))
            .andExpect(jsonPath("$.subMenu").value("academy"))
            .andExpect(jsonPath("$.membersOnly").value(true))
            .andExpect(jsonPath("$.version").value(1))
        missing
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_ARTICLE_NOT_FOUND"))
    }

    @DisplayName("분류는 관리자만 정할 수 있고 거절된 요청은 값을 바꾸지 않는다")
    @Test
    fun classifyIsAdminOnly() {
        // given
        val body = """{"group":"travel","subMenu":"mustEat","membersOnly":true}"""

        // when
        val anonymous = mockMvc.perform(classify(body))
        val member = mockMvc.perform(classify(body).with(asMember))
        val afterRejected = stored()
        val admin = mockMvc.perform(classify(body).with(asAdmin))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(Stored(null, null, false, 0), afterRejected)
        admin
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.articleId").value(articleId))
            .andExpect(jsonPath("$.group").value("travel"))
            .andExpect(jsonPath("$.subMenu").value("mustEat"))
            .andExpect(jsonPath("$.membersOnly").value(true))
            .andExpect(jsonPath("$.version").value(1))
        assertEquals(Stored("TRAVEL", "MUST_EAT", true, 1), stored())
    }

    @DisplayName("회원 전용을 보내지 않으면 회원 전용이 아닌 글로 저장한다")
    @Test
    fun membersOnlyDefaultsToFalse() {
        // given
        val body = """{"group":"news"}"""

        // when
        val result = mockMvc.perform(classify(body).with(asAdmin))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.subMenu").doesNotExist())
            .andExpect(jsonPath("$.membersOnly").value(false))
        assertEquals(Stored("NEWS", null, false, 1), stored())
    }

    @DisplayName("묶음에 속하지 않는 하위 메뉴는 400 ARCHIVE_CLASSIFICATION_INVALID 이고 저장하지 않는다")
    @Test
    fun rejectsMismatchedPair() {
        // given
        val body = """{"group":"travel","subMenu":"academy"}"""

        // when
        val result = mockMvc.perform(classify(body).with(asAdmin))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CLASSIFICATION_INVALID"))
        assertEquals(Stored(null, null, false, 0), stored())
    }

    @DisplayName("C1 K-Guide 묶음은 하위 메뉴와 함께 저장하고 공개 목록의 그 하위 메뉴에만 나온다")
    @Test
    fun storesGuideSubMenu() {
        // given
        val body = """{"group":"guide","subMenu":"taxRefund"}"""
        val list = "/api/idolglow/articles?archiveGroup=guide&archiveSubMenu="

        // when
        val result = mockMvc.perform(classify(body).with(asAdmin))
        val sameSubMenu = mockMvc.perform(get(list + "taxRefund"))
        val otherSubMenu = mockMvc.perform(get(list + "visa"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.group").value("guide"))
            .andExpect(jsonPath("$.subMenu").value("taxRefund"))
        assertEquals(Stored("GUIDE", "GUIDE_TAX_REFUND", false, 1), stored())
        sameSubMenu
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[?(@.articleSlug == '$articleSlug')].archiveSubMenu").value("taxRefund"))
        otherSubMenu
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[?(@.articleSlug == '$articleSlug')]").isEmpty)
    }

    @DisplayName("C1 K-Guide 묶음에 하위 메뉴가 없으면 400 ARCHIVE_CLASSIFICATION_INVALID 이고 저장하지 않는다")
    @Test
    fun rejectsGuideWithoutSubMenu() {
        // given
        val body = """{"group":"guide","membersOnly":true}"""

        // when
        val result = mockMvc.perform(classify(body).with(asAdmin))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CLASSIFICATION_INVALID"))
        assertEquals(Stored(null, null, false, 0), stored())
    }

    @DisplayName("이미 분류된 글에 틀린 짝을 보내면 앞의 분류가 그대로 남는다")
    @Test
    fun rejectedChangeKeepsPreviousClassification() {
        // given
        mockMvc
            .perform(classify("""{"group":"glow","subMenu":"academy"}""").with(asAdmin))
            .andExpect(status().isOk)

        // when
        val result = mockMvc.perform(classify("""{"group":"news","subMenu":"academy"}""").with(asAdmin))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CLASSIFICATION_INVALID"))
        assertEquals(Stored("GLOW", "ACADEMY", false, 1), stored())
    }

    @DisplayName("분류를 바꿔도 기사의 제목·본문·태그는 그대로다")
    @Test
    fun classificationKeepsArticleContent() {
        // given
        val before = content()

        // when
        val result =
            mockMvc.perform(classify("""{"group":"glow","subMenu":"schoolExperience"}""").with(asAdmin))

        // then
        result.andExpect(status().isOk)
        assertEquals(before, content())
        assertEquals(Content("$token 제목", "첫 문단\n\n| 표 | 값 |\n\n`코드` 😀 日本語 中文", "트렌드"), before)
    }

    @DisplayName("같은 분류를 다시 보내면 버전이 오르지 않는다")
    @Test
    fun sameClassificationKeepsVersion() {
        // given
        val body = """{"group":"travel","subMenu":"travelLodging","membersOnly":true}"""
        mockMvc.perform(classify(body).with(asAdmin)).andExpect(status().isOk)

        // when
        val result = mockMvc.perform(classify(body).with(asAdmin))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.version").value(1))
        assertEquals(Stored("TRAVEL", "TRAVEL_LODGING", true, 1), stored())
    }

    @DisplayName("아카이브에서 빼면 묶음·하위 메뉴·회원 전용이 함께 비워지고 기사는 남는다")
    @Test
    fun removeClearsClassification() {
        // given
        mockMvc
            .perform(classify("""{"group":"travel","subMenu":"mustEat","membersOnly":true}""").with(asAdmin))
            .andExpect(status().isOk)

        // when
        val anonymous = mockMvc.perform(delete(path()))
        val member = mockMvc.perform(delete(path()).with(asMember))
        val afterRejected = stored()
        val admin = mockMvc.perform(delete(path()).with(asAdmin))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(Stored("TRAVEL", "MUST_EAT", true, 1), afterRejected)
        admin.andExpect(status().isNoContent)
        assertEquals(Stored(null, null, false, 2), stored())
        assertEquals("$token 제목", content().title)
    }

    @DisplayName("없는 기사는 404 ARCHIVE_ARTICLE_NOT_FOUND 다")
    @Test
    fun unknownArticleIsNotFound() {
        // given
        val unknown = "/admin/issues/$issueSlug/articles/$token-none/archive"

        // when
        val result =
            mockMvc.perform(
                put(unknown)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"group":"news"}""")
                    .with(asAdmin),
            )

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_ARTICLE_NOT_FOUND"))
    }

    private fun path(): String = "/admin/issues/$issueSlug/articles/$articleSlug/archive"

    private fun classify(body: String): MockHttpServletRequestBuilder =
        put(path()).contentType(MediaType.APPLICATION_JSON).content(body)

    private fun stored(): Stored =
        jdbcTemplate.queryForObject(
            "select archive_group, archive_sub_menu, archive_members_only, archive_version " +
                "from idolglow_articles where id = ?",
            { rs, _ -> Stored(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getLong(4)) },
            articleId,
        )!!

    private fun content(): Content =
        Content(
            title =
                jdbcTemplate.queryForObject(
                    "select title from idolglow_articles where id = ?",
                    String::class.java,
                    articleId,
                )!!,
            body =
                jdbcTemplate.queryForObject(
                    "select body from idolglow_article_sections where article_id = ?",
                    String::class.java,
                    articleId,
                )!!,
            tag =
                jdbcTemplate.queryForObject(
                    "select tag_name from idolglow_article_tags where article_id = ?",
                    String::class.java,
                    articleId,
                )!!,
        )

    private fun seedArticle(): Long =
        transactionTemplate.execute {
            val issue =
                IdolGlowIssue.create(
                    slug = issueSlug,
                    volume = VOLUME_BASE + Random.nextInt(VOLUME_RANGE),
                    issueDate = LocalDate.of(2001, 3, 1),
                    coverImageUrl = "https://example.com/cover.jpg",
                    teaser = "$token 소개 문구",
                )
            issue.addArticle(IdolGlowArticle.create(issue, articleSlug, draft()))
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
            sections =
                listOf(
                    IdolGlowArticleSectionDraft(
                        heading = "소제목",
                        body = "첫 문단\n\n| 표 | 값 |\n\n`코드` 😀 日本語 中文",
                        note = null,
                    ),
                ),
            galleryImageUrls = listOf("https://example.com/hero.jpg"),
            tags = listOf("트렌드"),
        )

    private data class Stored(
        val group: String?,
        val subMenu: String?,
        val membersOnly: Boolean,
        val version: Long,
    )

    private data class Content(
        val title: String,
        val body: String,
        val tag: String,
    )

    companion object {
        private const val VOLUME_BASE = 700_000
        private const val VOLUME_RANGE = 200_000
    }
}
