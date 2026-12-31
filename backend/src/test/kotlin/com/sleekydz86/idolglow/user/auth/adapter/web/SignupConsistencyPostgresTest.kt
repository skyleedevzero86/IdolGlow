package com.sleekydz86.idolglow.user.auth.adapter.web

import com.sleekydz86.idolglow.support.PostgresFlywayIntegrationTest
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationStatus
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationToken
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationType
import com.sleekydz86.idolglow.user.auth.infrastructure.SignupVerificationTokenRepository
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

@DisplayName("일반 회원가입 정합성 PostgreSQL")
class SignupConsistencyPostgresTest : PostgresFlywayIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var tokenRepository: SignupVerificationTokenRepository

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("이메일을 대문자로 넣어도 가입되고 소문자로 저장되며 같은 비밀번호로 로그인된다")
    @Test
    fun memberCanSignUpAndLogIn() {
        // given
        val suffix = suffix()
        val email = "ok$suffix@test.com"
        verify(email)

        // when
        val signup = signup(email.uppercase(), "ok$suffix")
        val login = send("/auth/password/login", mapOf("email" to email, "password" to PASSWORD))

        // then
        assertEquals(200, signup.status)
        assertEquals(email, userRepository.findByEmail(email)?.email)
        assertEquals(200, login.status)
    }

    @DisplayName("같은 이메일로 동시에 가입하면 한 명만 200 이고 나머지는 409 이며 회원은 한 명이다")
    @Test
    fun concurrentSameEmailCreatesOneMember() {
        // given
        val suffix = suffix()
        val email = "cc$suffix@test.com"
        repeat(THREADS) { verify(email) }

        // when
        val responses = together { index -> signup(email, "c$index$suffix") }

        // then
        assertEquals(listOf(200) + List(THREADS - 1) { 409 }, responses.map { it.status }.sorted())
        assertEquals(THREADS - 1, responses.count { "EMAIL_ALREADY_REGISTERED" in it.contentAsString })
        assertEquals(1, countBy("email", email))
    }

    @DisplayName("다른 이메일이 같은 닉네임으로 동시에 가입하면 한 명만 200 이고 나머지는 409 다")
    @Test
    fun concurrentSameNicknameCreatesOneMember() {
        // given
        val suffix = suffix()
        repeat(THREADS) { verify("n$it$suffix@test.com") }

        // when
        val responses = together { index -> signup("n$index$suffix@test.com", "nn$suffix") }

        // then
        assertEquals(listOf(200) + List(THREADS - 1) { 409 }, responses.map { it.status }.sorted())
        assertEquals(THREADS - 1, responses.count { "NICKNAME_ALREADY_REGISTERED" in it.contentAsString })
        assertEquals(1, countBy("nickname", "nn$suffix"))
    }

    private fun together(call: (Int) -> MockHttpServletResponse): List<MockHttpServletResponse> {
        val ready = CountDownLatch(THREADS)
        val start = CountDownLatch(1)
        return Executors.newFixedThreadPool(THREADS).use { pool ->
            val futures =
                (0 until THREADS).map { index ->
                    pool.submit<MockHttpServletResponse> {
                        ready.countDown()
                        start.await()
                        call(index)
                    }
                }
            ready.await()
            start.countDown()
            futures.map { it.get() }
        }
    }

    private fun signup(
        email: String,
        nickname: String,
    ): MockHttpServletResponse =
        send(
            "/auth/signup",
            mapOf("email" to email, "nickname" to nickname, "password" to PASSWORD, "subscribeToUpdates" to false),
        )

    private fun send(
        path: String,
        body: Map<String, Any>,
    ): MockHttpServletResponse =
        mockMvc
            .perform(
                post(path).contentType(MediaType.APPLICATION_JSON).content(ObjectMapper().writeValueAsString(body)),
            ).andReturn()
            .response

    private fun verify(email: String) {
        val now = LocalDateTime.now()
        tokenRepository.save(
            SignupVerificationToken(
                token = UUID.randomUUID().toString(),
                type = SignupVerificationType.EMAIL_SIGNUP_VERIFY,
                email = email,
                status = SignupVerificationStatus.VERIFIED,
                requestedIp = "127.0.0.1",
                expiresAt = now.plusMinutes(5),
                createdAt = now,
                confirmedAt = now,
            ),
        )
    }

    private fun countBy(
        column: String,
        value: String,
    ): Int? = jdbcTemplate.queryForObject("select count(*) from users where $column = ?", Int::class.java, value)

    private fun suffix(): String =
        UUID
            .randomUUID()
            .toString()
            .take(SUFFIX_LENGTH)

    companion object {
        private const val THREADS = 4
        private const val SUFFIX_LENGTH = 7
        private const val PASSWORD = "ValidPass2468"
    }
}
