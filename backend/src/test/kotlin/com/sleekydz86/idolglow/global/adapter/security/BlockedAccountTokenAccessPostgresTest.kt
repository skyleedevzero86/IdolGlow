package com.sleekydz86.idolglow.global.adapter.security

import com.sleekydz86.idolglow.idolglowissue.adapter.web.ExpiredAccessTokens
import com.sleekydz86.idolglow.payment.domain.TossBillingKeyDeletionStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.TestingAuthenticationToken
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("막힌 계정의 남은 로그인 토큰은 보호된 요청을 통과하지 못한다")
class BlockedAccountTokenAccessPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("탈퇴·정지·거절된 회원이 남은 토큰으로 알림 수를 조회하면 403 과 그 상태의 오류 코드다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("WITHDRAWN,ACCOUNT_WITHDRAWN", "SUSPENDED,ACCOUNT_SUSPENDED", "REJECTED,ACCOUNT_REJECTED")
    fun blockedAccountIsForbidden(
        accountStatus: String,
        errorCode: String,
    ) {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        moveStatus(user, accountStatus)

        // when
        val result = unreadCount(token)

        // then
        result.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value(errorCode))
    }

    @DisplayName("정지된 관리자가 남은 토큰으로 회원 목록을 조회하면 403 ACCOUNT_SUSPENDED 다")
    @Test
    fun suspendedAdminCannotReadMembers() {
        // given
        val admin = fixture.persistUser()
        jdbcTemplate.update("update users set role = 'ADMIN' where id = ?", admin.id)
        val token = bearer(admin, UserRole.ADMIN)
        moveStatus(admin, "SUSPENDED")

        // when
        val result = mockMvc.perform(get("/admin/users").header(HttpHeaders.AUTHORIZATION, token))

        // then
        result.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("ACCOUNT_SUSPENDED"))
    }

    @DisplayName("승인되었거나 승인을 기다리는 회원의 토큰은 그대로 200 이다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["APPROVED", "PENDING"])
    fun usableAccountPasses(accountStatus: String) {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        moveStatus(user, accountStatus)

        // when
        val result = unreadCount(token)

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.count").value(0))
    }

    @DisplayName("정지를 풀면 같은 토큰으로 다시 200 이다")
    @Test
    fun releasedAccountPassesAgain() {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        moveStatus(user, "SUSPENDED")
        val blocked = unreadCount(token)
        moveStatus(user, "APPROVED")

        // when
        val released = unreadCount(token)

        // then
        blocked.andExpect(status().isForbidden)
        released.andExpect(status().isOk)
    }

    @DisplayName("정지된 회원의 토큰이 붙어 있어도 누구나 보는 화면은 200 이다")
    @Test
    fun publicPageStaysOpen() {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        moveStatus(user, "SUSPENDED")

        // when
        val result = mockMvc.perform(get("/api/idolglow/issues").header(HttpHeaders.AUTHORIZATION, token))

        // then
        result.andExpect(status().isOk)
    }

    @DisplayName("정지된 회원의 자기 카드 끄기 요청은 막지 않고 200 이다")
    @Test
    fun blockedAccountCanStillRemoveOwnCard() {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        val card = methodRepository.save(cardOf(user))
        moveStatus(user, "SUSPENDED")

        // when
        val result =
            mockMvc.perform(
                post("/payments/toss/billing/methods/${card.id}/deactivate").header(HttpHeaders.AUTHORIZATION, token),
            )

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.id").value(card.id))
    }

    @DisplayName("정지된 회원이 남은 토큰으로 GraphQL 내 정보를 부르면 ACCOUNT_SUSPENDED 이고 정보를 주지 않는다")
    @Test
    fun blockedAccountCannotReadGraphQlProfile() {
        // given
        val user = fixture.persistUser()
        val token = bearer(user, UserRole.USER)
        moveStatus(user, "SUSPENDED")

        // when
        val body = graphQl(post("/graphql").header(HttpHeaders.AUTHORIZATION, token), "{ me { id email } }")

        // then
        assertEquals("ACCOUNT_SUSPENDED", errorCodeOf(body))
        assertEquals(false, body.toString().contains(user.email))
    }

    @DisplayName("정지된 회원이 남은 토큰으로 GraphQL 찜을 누르면 ACCOUNT_SUSPENDED 이고 찜이 저장되지 않는다")
    @Test
    fun blockedAccountCannotChangeDataThroughGraphQl() {
        // given
        val user = fixture.persistUser()
        val productId = fixture.persistOpenSlot().productId
        val token = bearer(user, UserRole.USER)
        moveStatus(user, "SUSPENDED")
        val mutation = "mutation { toggleWish(productId: \"$productId\") { wished } }"

        // when
        val body = graphQl(post("/graphql").header(HttpHeaders.AUTHORIZATION, token), mutation)

        // then
        assertEquals("ACCOUNT_SUSPENDED", errorCodeOf(body))
        assertEquals(0, wishCountOf(user))
    }

    @DisplayName("소셜 로그인 세션이 있어도 정지된 뒤 토큰을 빼고 부르면 401 UNAUTHENTICATED 다")
    @Test
    fun sessionDoesNotKeepTokenLogin() {
        // given
        val user = fixture.persistUser()
        val session = socialSession()
        val request = get("/notifications/unread-count").session(session)
        val withToken = mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(user, UserRole.USER)))
        moveStatus(user, "SUSPENDED")

        // when
        val sessionOnly = mockMvc.perform(get("/notifications/unread-count").session(session))

        // then
        withToken.andExpect(status().isOk)
        sessionOnly.andExpect(status().isUnauthorized).andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
    }

    @DisplayName("소셜 회원번호가 다른 회원의 번호와 같아도 만료된 토큰은 세션으로 넘어가지 않고 401 UNAUTHENTICATED 다")
    @Test
    fun expiredTokenDoesNotFallBackToSocialSession() {
        // given
        val user = fixture.persistUser()
        val other = fixture.persistUser()
        val token = jwtProvider.generateToken(user.id, UserRole.USER).accessToken
        val expired = "Bearer ${ExpiredAccessTokens.from(context, token)}"
        val session = socialSession(other.id.toString())

        // when
        val result =
            mockMvc.perform(
                get("/notifications/unread-count").session(session).header(HttpHeaders.AUTHORIZATION, expired),
            )

        // then
        result.andExpect(status().isUnauthorized).andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
    }

    private fun unreadCount(token: String): ResultActions =
        mockMvc.perform(get("/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, token))

    private fun graphQl(
        request: MockHttpServletRequestBuilder,
        query: String,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val result = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(content))
        val started = result.andReturn()
        val finished = if (started.request.isAsyncStarted) mockMvc.perform(asyncDispatch(started)) else result
        return objectMapper.readTree(finished.andReturn().response.contentAsString)
    }

    private fun errorCodeOf(body: JsonNode): String? =
        body
            .get("errors")
            ?.get(0)
            ?.get("extensions")
            ?.get("errorCode")
            ?.asString()

    private fun wishCountOf(user: User): Int =
        jdbcTemplate.queryForObject("select count(*) from wishes where user_id = ?", Int::class.java, user.id)!!

    private fun cardOf(user: User) =
        TossBillingMethod(
            userId = user.id,
            customerKey = "idolglow-user-${user.id}",
            billingKey = "blocked-test-billing-key-${user.id}",
            cardCompany = "신한",
            cardNumber = "43301234****123*",
            active = false,
            deletionStatus = TossBillingKeyDeletionStatus.DELETED,
        )

    private fun socialSession(socialId: String = SOCIAL_ID): MockHttpSession {
        val social = TestingAuthenticationToken(socialId, "", "OAUTH2_USER")
        return MockHttpSession().apply { setAttribute(SPRING_SECURITY_CONTEXT_KEY, SecurityContextImpl(social)) }
    }

    private fun bearer(
        user: User,
        role: UserRole,
    ): String = "Bearer ${jwtProvider.generateToken(user.id, role).accessToken}"

    private fun moveStatus(
        user: User,
        accountStatus: String,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", accountStatus, user.id)
    }

    companion object {
        private const val SOCIAL_ID = "109876543210987654321"
    }
}
