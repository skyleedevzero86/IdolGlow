package com.sleekydz86.idolglow.idolglowissue.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.payment.application.BillingDefaults
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.hamcrest.Matchers.hasSize
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("아카이브 회원 전용 글의 본문 잠금")
class IdolGlowArticleBodyLockPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    private val userIds = mutableListOf<Long>()

    private val asAdmin = user("1").roles("ADMIN")

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 회원 전용 글")
        fillGalleryAndQuote()
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from archive_outbox where target_id = ?", article.id)
        fixture.cleanup()
        userIds.forEach { id ->
            jdbcTemplate.update("delete from toss_billing_subscriptions where user_id = ?", id)
            jdbcTemplate.update("delete from toss_billing_methods where user_id = ?", id)
            jdbcTemplate.update("delete from users where id = ?", id)
        }
    }

    @DisplayName("로그인하지 않은 방문자는 회원 전용 글의 제목과 요약만 받고 본문·갤러리·인용구는 비어 있다")
    @Test
    fun visitorGetsLockedArticle() {
        // given
        classify(membersOnly = true)

        // when
        val result = detail(null)

        // then
        expectLocked(result)
    }

    @DisplayName("이용권이 없는 일반 회원은 회원 전용 글의 본문을 받지 못한다")
    @Test
    fun memberWithoutPassGetsLockedArticle() {
        // given
        classify(membersOnly = true)
        val userId = persistUser()

        // when
        val result = detail(bearer(userId, UserRole.USER))

        // then
        expectLocked(result)
    }

    @DisplayName("이용권이 끝난 회원은 회원 전용 글의 본문을 받지 못한다")
    @Test
    fun memberWithEndedPassGetsLockedArticle() {
        // given
        classify(membersOnly = true)
        val userId = persistMember(TossBillingSubscriptionStatus.CANCELED)

        // when
        val result = detail(bearer(userId, UserRole.USER))

        // then
        expectLocked(result)
    }

    @DisplayName("첫 결제가 끝나지 않은 구독 회원은 회원 전용 글의 본문을 받지 못한다")
    @Test
    fun memberAwaitingFirstChargeGetsLockedArticle() {
        // given
        classify(membersOnly = true)
        val userId = persistMember(TossBillingSubscriptionStatus.ACTIVE, awaitingFirstCharge = true)

        // when
        val result = detail(bearer(userId, UserRole.USER))

        // then
        expectLocked(result)
    }

    @DisplayName("이용권 회원이라도 만료된 토큰으로 부르면 방문자로 보고 본문을 주지 않는다")
    @Test
    fun expiredTokenIsTreatedAsVisitor() {
        // given
        classify(membersOnly = true)
        val userId = persistMember(TossBillingSubscriptionStatus.ACTIVE)

        // when
        val result = detail("Bearer ${expiredToken(userId)}")

        // then
        expectLocked(result)
    }

    @DisplayName("이용권이 살아 있어도 정지된 회원의 토큰으로는 회원 전용 글의 본문을 받지 못한다")
    @Test
    fun suspendedMemberGetsLockedArticle() {
        // given
        classify(membersOnly = true)
        val userId = persistMember(TossBillingSubscriptionStatus.ACTIVE)
        val token = bearer(userId, UserRole.USER)
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", userId)

        // when
        val result = detail(token)

        // then
        expectLocked(result)
    }

    @DisplayName("이용권이 살아 있는 회원은 회원 전용 글의 본문·갤러리·인용구를 받는다")
    @Test
    fun activeMemberGetsBody() {
        // given
        classify(membersOnly = true)
        val userId = persistMember(TossBillingSubscriptionStatus.ACTIVE)

        // when
        val result = detail(bearer(userId, UserRole.USER))

        // then
        expectOpen(result)
    }

    @DisplayName("관리자와 운영자는 이용권이 없어도 회원 전용 글의 본문을 받는다")
    @ParameterizedTest(name = "{0}")
    @EnumSource(value = UserRole::class, names = ["ADMIN", "OPERATOR"])
    fun staffGetsBody(role: UserRole) {
        // given
        classify(membersOnly = true)
        val userId = persistUser()

        // when
        val result = detail(bearer(userId, role))

        // then
        expectOpen(result)
    }

    @DisplayName("승인 담당 역할은 이용권이 없으면 회원 전용 글의 본문을 받지 못한다")
    @Test
    fun approverWithoutPassGetsLockedArticle() {
        // given
        classify(membersOnly = true)
        val userId = persistUser()

        // when
        val result = detail(bearer(userId, UserRole.APPROVER))

        // then
        expectLocked(result)
    }

    @DisplayName("회원 전용 표시가 없는 여행 글은 방문자도 본문을 받고 locked 는 false 다")
    @Test
    fun travelArticleWithoutFlagIsOpen() {
        // given
        classify(membersOnly = false)

        // when
        val result = detail(null)

        // then
        expectOpen(result)
    }

    @DisplayName("아카이브로 분류하지 않은 기사는 방문자도 본문을 받고 locked 는 false 다")
    @Test
    fun unclassifiedArticleIsOpen() {
        // given
        val unclassified = article

        // when
        val result = detail(null, unclassified)

        // then
        expectOpen(result)
    }

    private fun expectLocked(result: ResultActions) {
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.title").value("${fixture.token} 회원 전용 글"))
            .andExpect(jsonPath("$.summary").value("요약"))
            .andExpect(jsonPath("$.heroImageUrl").value("https://example.com/hero.jpg"))
            .andExpect(jsonPath("$.locked").value(true))
            .andExpect(jsonPath("$.sections", hasSize<Any>(0)))
            .andExpect(jsonPath("$.galleryImageUrls", hasSize<Any>(0)))
            .andExpect(jsonPath("$.highlightQuote").value(nullValue()))
    }

    private fun expectOpen(result: ResultActions) {
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.locked").value(false))
            .andExpect(jsonPath("$.sections", hasSize<Any>(1)))
            .andExpect(jsonPath("$.sections[0].paragraphs[0]").value("잠긴 본문"))
            .andExpect(jsonPath("$.galleryImageUrls", hasSize<Any>(OPEN_GALLERY.size)))
            .andExpect(jsonPath("$.galleryImageUrls[0]").value(OPEN_GALLERY[0]))
            .andExpect(jsonPath("$.galleryImageUrls[1]").value(OPEN_GALLERY[1]))
            .andExpect(jsonPath("$.galleryImageUrls[2]").value(OPEN_GALLERY[2]))
            .andExpect(jsonPath("$.galleryImageUrls[3]").value(OPEN_GALLERY[3]))
            .andExpect(jsonPath("$.highlightQuote").value("인용구"))
    }

    private fun detail(
        authorization: String?,
        target: GlowFeedFixture.FeedArticle = article,
    ): ResultActions {
        val request = get("/api/idolglow/issues/${target.issueSlug}/articles/${storedSlug(target)}")
        authorization?.let { request.header(HttpHeaders.AUTHORIZATION, it) }
        return mockMvc.perform(request)
    }

    private fun fillGalleryAndQuote() {
        val body =
            mapOf(
                "title" to "${fixture.token} 회원 전용 글",
                "kicker" to "부제",
                "summary" to "요약",
                "category" to "ARTICLE",
                "formatLabel" to "아티클",
                "heroImageUrl" to "https://example.com/hero.jpg",
                "cardImageUrl" to "https://example.com/card.jpg",
                "galleryImageUrls" to listOf("https://example.com/gallery.jpg"),
                "tags" to listOf("트렌드"),
                "authorName" to "기자",
                "authorEmail" to "writer@example.com",
                "creditLine" to "크레딧",
                "highlightQuote" to "인용구",
                "sections" to listOf(mapOf("heading" to null, "body" to "잠긴 본문", "note" to null)),
            )
        mockMvc
            .perform(
                put("/admin/issues/${article.issueSlug}/articles/${article.articleSlug}")
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(body)),
            ).andExpect(status().isOk)
    }

    private fun classify(membersOnly: Boolean) {
        mockMvc
            .perform(
                put("/admin/issues/${article.issueSlug}/articles/${storedSlug(article)}/archive")
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"group":"travel","subMenu":"mustEat","membersOnly":$membersOnly}"""),
            ).andExpect(status().isOk)
    }

    private fun storedSlug(target: GlowFeedFixture.FeedArticle): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, target.id)!!

    private fun persistUser(): Long {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(SUFFIX_LENGTH)
        val user = userJpaRepository.save(User(email = "lock$suffix@test.com", nickname = Nickname.of("l$suffix")))
        userIds += user.id
        return user.id
    }

    private fun persistMember(
        status: TossBillingSubscriptionStatus,
        awaitingFirstCharge: Boolean = false,
    ): Long {
        val userId = persistUser()
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = userId,
                    customerKey = "idolglow-user-$userId",
                    billingKey = "lock-test-billing-key-$userId",
                    cardCompany = "신한",
                    cardNumber = "43301234****123*",
                    isDefault = true,
                ),
            )
        subscriptionRepository.save(
            TossBillingSubscription(
                userId = userId,
                billingMethod = method,
                orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                amount = BillingDefaults.MONTHLY_AMOUNT,
                status = status,
                nextBillingAt = LocalDateTime.now().plusDays(NEXT_BILLING_DAYS),
                awaitingFirstCharge = awaitingFirstCharge,
            ),
        )
        return userId
    }

    private fun bearer(
        userId: Long,
        role: UserRole,
    ): String = "Bearer ${jwtProvider.generateToken(userId, role).accessToken}"

    private fun expiredToken(userId: Long): String =
        ExpiredAccessTokens.from(applicationContext, jwtProvider.generateToken(userId, UserRole.USER).accessToken)

    companion object {
        private const val SUFFIX_LENGTH = 6
        private const val NEXT_BILLING_DAYS = 20L
        private val OPEN_GALLERY =
            listOf(
                "https://example.com/hero.jpg",
                "https://example.com/card.jpg",
                "https://example.com/gallery.jpg",
                "https://example.com/cover.jpg",
            )
    }
}
