package com.sleekydz86.idolglow.platform.auth.adapter.web

import com.sleekydz86.idolglow.platform.auth.util.JwtTokenUtil
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserRole
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("플랫폼 회원가입 경로는 밖에서 부를 수 없다")
@TestPropertySource(properties = ["platform.auth.enabled=true"])
class PlatformRegisterClosedPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("비로그인 가입 요청은 401 UNAUTHORIZED 이고 회원이 생기지 않는다")
    @Test
    fun visitorCannotRegister() {
        // given
        val email = "new${suffix()}@test.com"

        // when
        val response = send(post(REGISTER), email)

        // then
        assertEquals(UNAUTHORIZED, response.status)
        assertEquals(true, response.contentAsString.contains("\"errorCode\":\"UNAUTHORIZED\""))
        assertEquals(null, userRepository.findByEmail(email))
    }

    @DisplayName("정지 회원의 이메일을 대문자로 바꿔 보내도 비밀번호와 정지 상태가 그대로다")
    @Test
    fun upperCaseEmailDoesNotTouchSuspendedMember() {
        // given
        val user = persist(UserAccountStatus.SUSPENDED)

        // when
        val response = send(post(REGISTER), user.email.uppercase())

        // then
        val after = userRepository.findById(user.id)!!
        assertEquals(UNAUTHORIZED, response.status)
        assertEquals(false, response.contentAsString.contains("password"))
        assertEquals(user.passwordHash, after.passwordHash)
        assertEquals(UserAccountStatus.SUSPENDED, after.accountStatus)
        assertEquals(user.nickname, after.nickname)
    }

    @DisplayName("플랫폼 토큰으로 로그인했어도 가입 경로는 403 이고 회원이 생기지 않는다")
    @Test
    fun loggedInUserCannotRegister() {
        // given
        val caller = persist(UserAccountStatus.APPROVED)
        val email = "new${suffix()}@test.com"
        val token = "Bearer ${jwtTokenUtil.generateAccessToken(caller.email, PlatformUserRole.USER)}"

        // when
        val response = send(post(REGISTER).header(HttpHeaders.AUTHORIZATION, token), email)

        // then
        assertEquals(FORBIDDEN, response.status)
        assertEquals(null, userRepository.findByEmail(email))
    }

    private fun send(
        request: MockHttpServletRequestBuilder,
        email: String,
    ): MockHttpServletResponse {
        val body = mapOf("email" to email, "password" to "Attacker!2468", "username" to "atk${suffix()}")
        val content = ObjectMapper().writeValueAsString(body)
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(content)).andReturn().response
    }

    private fun persist(status: UserAccountStatus): User {
        val suffix = suffix()
        return userRepository.save(
            User(
                email = "pr$suffix@test.com",
                nickname = Nickname.of("pr$suffix"),
                passwordHash = passwordEncoder.encode("ValidPass!2468"),
                accountStatus = status,
            ),
        )
    }

    private fun suffix(): String =
        UUID
            .randomUUID()
            .toString()
            .take(SUFFIX_LENGTH)

    companion object {
        private const val REGISTER = "/platform/auth/register"
        private const val SUFFIX_LENGTH = 7
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
    }
}
