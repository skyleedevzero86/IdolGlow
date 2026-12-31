package com.sleekydz86.idolglow.user.auth.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("비밀번호 로그인 연속 실패 제한")
class PasswordLoginAttemptLimitPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("다섯 번 틀린 뒤에는 맞는 비밀번호도 429 LOGIN_ATTEMPTS_EXCEEDED 이고 토큰을 주지 않는다")
    @Test
    fun correctPasswordIsRefusedAfterFiveFailures() {
        // given
        val user = persist()
        val failures = List(LIMIT) { login(user.email, WRONG).status }

        // when
        val response = login(user.email, PASSWORD)

        // then
        assertEquals(List(LIMIT) { UNAUTHORIZED }, failures)
        assertEquals(TOO_MANY_REQUESTS, response.status)
        assertEquals("LOGIN_ATTEMPTS_EXCEEDED", errorCodeOf(response))
        assertTrue(response.getHeader(HttpHeaders.RETRY_AFTER)!!.toLong() in 1..WINDOW_SECONDS)
        assertEquals(null, response.getHeader(HttpHeaders.SET_COOKIE))
        assertEquals("APPROVED", statusOf(user))
    }

    @DisplayName("네 번 틀리고 맞게 로그인하면 200 이고 틀린 횟수를 처음부터 다시 센다")
    @Test
    fun successStartsCountingAgain() {
        // given
        val user = persist()
        repeat(LIMIT - 1) { login(user.email, WRONG) }

        // when
        val success = login(user.email, PASSWORD).status
        val failures = List(LIMIT) { login(user.email, WRONG).status }

        // then
        assertEquals(OK, success)
        assertEquals(List(LIMIT) { UNAUTHORIZED }, failures)
    }

    @DisplayName("한 계정이 막혀도 다른 계정은 로그인된다")
    @Test
    fun otherAccountIsNotAffected() {
        // given
        val target = persist()
        val other = persist()
        repeat(LIMIT + 1) { login(target.email, WRONG) }

        // when
        val status = login(other.email, PASSWORD).status

        // then
        assertEquals(OK, status)
    }

    @DisplayName("없는 이메일도 여섯 번째에는 429 라서 가입 여부를 알 수 없다")
    @Test
    fun unknownEmailIsLimitedTheSameWay() {
        // given
        val email = "none${suffix()}@test.com"
        val failures = List(LIMIT) { login(email, WRONG).status }

        // when
        val response = login(email, WRONG)

        // then
        assertEquals(List(LIMIT) { UNAUTHORIZED }, failures)
        assertEquals(TOO_MANY_REQUESTS, response.status)
        assertEquals("LOGIN_ATTEMPTS_EXCEEDED", errorCodeOf(response))
    }

    @DisplayName("없는 이메일을 대문자로 바꿔 보내도 같은 계정으로 센다")
    @Test
    fun emailSpellingDoesNotSplitTheCount() {
        // given
        val email = "none${suffix()}@test.com"
        repeat(LIMIT - 1) { login(email, WRONG) }
        val upper = login(email.uppercase(), WRONG).status

        // when
        val response = login(email, WRONG)

        // then
        assertEquals(UNAUTHORIZED, upper)
        assertEquals(TOO_MANY_REQUESTS, response.status)
    }

    private fun login(
        email: String,
        password: String,
    ): MockHttpServletResponse {
        val body = objectMapper.writeValueAsString(mapOf("email" to email, "password" to password))
        return mockMvc
            .perform(post("/auth/password/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
            .response
    }

    private fun errorCodeOf(response: MockHttpServletResponse): String =
        objectMapper.readTree(response.contentAsString).get("errorCode").asString()

    private fun statusOf(user: User): String =
        jdbcTemplate.queryForObject("select account_status from users where id = ?", String::class.java, user.id)!!

    private fun persist(): User {
        val suffix = suffix()
        val hash = passwordEncoder.encode(PASSWORD)
        return userRepository.save(
            User(email = "la$suffix@test.com", nickname = Nickname.of("la$suffix"), passwordHash = hash),
        )
    }

    private fun suffix(): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(SUFFIX_LENGTH)

    companion object {
        private const val LIMIT = 5
        private const val WINDOW_SECONDS = 900L
        private const val SUFFIX_LENGTH = 8
        private const val PASSWORD = "ValidPass!2345"
        private const val WRONG = "WrongPass!2345"
        private const val OK = 200
        private const val UNAUTHORIZED = 401
        private const val TOO_MANY_REQUESTS = 429
    }
}
