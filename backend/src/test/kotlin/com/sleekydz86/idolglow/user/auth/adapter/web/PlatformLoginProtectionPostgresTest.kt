package com.sleekydz86.idolglow.user.auth.adapter.web

import com.sleekydz86.idolglow.platform.auth.adapter.web.filter.PlatformJwtAuthenticationFilter
import com.sleekydz86.idolglow.platform.auth.util.JwtTokenUtil
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserRole
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.TestingAuthenticationToken
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("플랫폼 로그인을 켠 서버의 로그인 보호")
@TestPropertySource(properties = ["platform.auth.enabled=true"])
class PlatformLoginProtectionPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var platformFilter: PlatformJwtAuthenticationFilter

    @Autowired private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .addFilters<DefaultMockMvcBuilder>(platformFilter)
                .build()
    }

    @DisplayName("맞는 비밀번호로 플랫폼 로그인을 하면 200 이다")
    @Test
    fun platformLoginSucceeds() {
        // given
        val user = persist()

        // when
        val response = login(PLATFORM, user.email, PASSWORD)

        // then
        assertEquals(OK, response.status)
    }

    @DisplayName("일반 로그인에서 다섯 번 틀린 계정은 플랫폼 로그인에서도 429 다")
    @Test
    fun platformLoginSharesTheCount() {
        // given
        val user = persist()
        repeat(LIMIT) { login(GENERAL, user.email, WRONG) }

        // when
        val response = login(PLATFORM, user.email, PASSWORD)

        // then
        assertEquals(TOO_MANY_REQUESTS, response.status)
        assertEquals("LOGIN_ATTEMPTS_EXCEEDED", errorCodeOf(response))
    }

    @DisplayName("플랫폼 로그인에서 다섯 번 틀린 계정은 일반 로그인에서도 429 다")
    @Test
    fun platformFailuresAreCounted() {
        // given
        val user = persist()
        repeat(LIMIT) { login(PLATFORM, user.email, WRONG) }

        // when
        val response = login(GENERAL, user.email, PASSWORD)

        // then
        assertEquals(TOO_MANY_REQUESTS, response.status)
        assertEquals("LOGIN_ATTEMPTS_EXCEEDED", errorCodeOf(response))
    }

    @DisplayName("플랫폼 로그인에 성공하면 틀린 횟수를 처음부터 다시 센다")
    @Test
    fun platformSuccessStartsCountingAgain() {
        // given
        val user = persist()
        repeat(LIMIT - 1) { login(GENERAL, user.email, WRONG) }
        val success = login(PLATFORM, user.email, PASSWORD).status

        // when
        val failures = List(LIMIT) { login(GENERAL, user.email, WRONG).status }

        // then
        assertEquals(OK, success)
        assertEquals(List(LIMIT) { UNAUTHORIZED }, failures)
    }

    @DisplayName("플랫폼 토큰으로 부른 적이 있는 세션도 정지된 뒤 토큰을 빼면 내 정보를 주지 않는다")
    @Test
    fun sessionDoesNotKeepPlatformTokenLogin() {
        // given
        val user = persist()
        val session = socialSession()
        val token = "Bearer ${jwtTokenUtil.generateAccessToken(user.email, PlatformUserRole.USER)}"
        val withToken = graphQlMe(post("/graphql").session(session).header(HttpHeaders.AUTHORIZATION, token))
        suspend(user)

        // when
        val sessionOnly = graphQlMe(post("/graphql").session(session))

        // then
        assertEquals(true, withToken.toString().contains(user.email))
        assertAnonymous(sessionOnly, user)
    }

    @DisplayName("플랫폼 로그인을 한 세션도 정지된 뒤 토큰 없이 부르면 내 정보를 주지 않는다")
    @Test
    fun sessionDoesNotKeepPlatformLogin() {
        // given
        val user = persist()
        val session = socialSession()
        val loggedIn = mockMvc.perform(loginRequest(PLATFORM, user.email, PASSWORD).session(session)).andReturn()
        suspend(user)

        // when
        val sessionOnly = graphQlMe(post("/graphql").session(session))

        // then
        assertEquals(OK, loggedIn.response.status)
        assertAnonymous(sessionOnly, user)
    }

    private fun login(
        path: String,
        email: String,
        password: String,
    ): MockHttpServletResponse = mockMvc.perform(loginRequest(path, email, password)).andReturn().response

    private fun loginRequest(
        path: String,
        email: String,
        password: String,
    ): MockHttpServletRequestBuilder {
        val body = objectMapper.writeValueAsString(mapOf("email" to email, "password" to password))
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body)
    }

    private fun graphQlMe(request: MockHttpServletRequestBuilder): JsonNode {
        val query = objectMapper.writeValueAsString(mapOf("query" to "{ me { id email } }"))
        val result = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(query))
        val started = result.andReturn()
        val finished = if (started.request.isAsyncStarted) mockMvc.perform(asyncDispatch(started)) else result
        return objectMapper.readTree(finished.andReturn().response.contentAsString)
    }

    private fun errorCodeOf(response: MockHttpServletResponse): String =
        objectMapper.readTree(response.contentAsString).get("errorCode").asString()

    private fun assertAnonymous(
        body: JsonNode,
        user: User,
    ) {
        assertEquals("UNAUTHORIZED", body.at("/errors/0/extensions/classification").asString())
        assertEquals(true, body.path("data").isNull)
        assertEquals(false, body.toString().contains(user.email))
    }

    private fun suspend(user: User) {
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", user.id)
    }

    private fun socialSession(): MockHttpSession {
        val social = TestingAuthenticationToken(SOCIAL_ID, "", "OAUTH2_USER")
        return MockHttpSession().apply { setAttribute(SPRING_SECURITY_CONTEXT_KEY, SecurityContextImpl(social)) }
    }

    private fun persist(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(SUFFIX_LENGTH)
        val hash = passwordEncoder.encode(PASSWORD)
        return userRepository.save(
            User(email = "pl$suffix@test.com", nickname = Nickname.of("pl$suffix"), passwordHash = hash),
        )
    }

    companion object {
        private const val GENERAL = "/auth/password/login"
        private const val PLATFORM = "/platform/auth/login"
        private const val LIMIT = 5
        private const val SUFFIX_LENGTH = 8
        private const val PASSWORD = "ValidPass!2468"
        private const val WRONG = "WrongPass!2468"
        private const val SOCIAL_ID = "109876543210987654321"
        private const val OK = 200
        private const val UNAUTHORIZED = 401
        private const val TOO_MANY_REQUESTS = 429
    }
}
