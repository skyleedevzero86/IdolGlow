package com.sleekydz86.idolglow.platform.auth.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.platform.auth.util.JwtTokenUtil
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserRole
import com.sleekydz86.idolglow.platform.user.infrastructure.recovery.RecoveryJtiStore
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
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.UUID

@DisplayName("플랫폼 계정 복구 경로는 밖에서 부를 수 없다")
@TestPropertySource(properties = ["platform.auth.enabled=true"])
class PlatformRecoveryClosedPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var jwtTokenUtil: JwtTokenUtil

    @Autowired private lateinit var recoveryJtiStore: RecoveryJtiStore

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("이메일과 닉네임이 맞아도 복구 시작은 401 UNAUTHORIZED 이고 복구 토큰을 주지 않는다")
    @Test
    fun visitorCannotStartRecovery() {
        // given
        val user = persist()

        // when
        val response = send(post(INITIATE), identityOf(user))

        // then
        assertEquals(UNAUTHORIZED, response.status)
        assertEquals(true, response.contentAsString.contains("\"errorCode\":\"UNAUTHORIZED\""))
        assertEquals(false, response.contentAsString.contains("recoveryToken"))
    }

    @DisplayName("쓸 수 있는 복구 토큰이 있어도 재설정은 401 이고 비밀번호가 바뀌지 않는다")
    @Test
    fun visitorCannotResetPassword() {
        // given
        val user = persist()

        // when
        val response = send(post(RESET), resetOf(user))

        // then
        assertEquals(UNAUTHORIZED, response.status)
        assertEquals(true, passwordIs(user, PASSWORD))
    }

    @DisplayName("플랫폼 토큰으로 로그인했어도 복구 시작과 재설정은 403 이고 비밀번호가 바뀌지 않는다")
    @Test
    fun loggedInUserCannotUseRecovery() {
        // given
        val caller = persist()
        val target = persist()
        val token = "Bearer ${jwtTokenUtil.generateAccessToken(caller.email, PlatformUserRole.USER)}"

        // when
        val started = send(post(INITIATE).header(HttpHeaders.AUTHORIZATION, token), identityOf(target))
        val reset = send(post(RESET).header(HttpHeaders.AUTHORIZATION, token), resetOf(target))

        // then
        assertEquals(FORBIDDEN, started.status)
        assertEquals(false, started.contentAsString.contains("recoveryToken"))
        assertEquals(FORBIDDEN, reset.status)
        assertEquals(true, passwordIs(target, PASSWORD))
    }

    @DisplayName("로그인한 회원이 현재 비밀번호를 맞게 넣으면 비밀번호 변경은 204 이고 새 비밀번호로 바뀐다")
    @Test
    fun memberCanStillChangeOwnPassword() {
        // given
        val user = persist()
        val token = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
        val body = mapOf("currentPassword" to PASSWORD, "newPassword" to NEW_PASSWORD)

        // when
        val response = send(patch("/users/password").header(HttpHeaders.AUTHORIZATION, token), body)

        // then
        assertEquals(NO_CONTENT, response.status)
        assertEquals(true, passwordIs(user, NEW_PASSWORD))
    }

    private fun send(
        request: MockHttpServletRequestBuilder,
        body: Map<String, String>,
    ): MockHttpServletResponse {
        val content = objectMapper.writeValueAsString(body)
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(content)).andReturn().response
    }

    private fun identityOf(user: User): Map<String, String> =
        mapOf("email" to user.email, "username" to user.nickname.value)

    private fun resetOf(user: User): Map<String, String> {
        val jti = UUID.randomUUID().toString()
        recoveryJtiStore.register(jti, Duration.ofMinutes(5))
        val token = jwtTokenUtil.generateRecoveryToken(user.email, user.nickname.value, jti)
        return mapOf("recoveryToken" to token, "newPassword" to NEW_PASSWORD, "confirmPassword" to NEW_PASSWORD)
    }

    private fun passwordIs(
        user: User,
        password: String,
    ): Boolean = passwordEncoder.matches(password, userRepository.findById(user.id)!!.passwordHash)

    private fun persist(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(SUFFIX_LENGTH)
        val hash = passwordEncoder.encode(PASSWORD)
        return userRepository.save(
            User(email = "rc$suffix@test.com", nickname = Nickname.of("rc$suffix"), passwordHash = hash),
        )
    }

    companion object {
        private const val INITIATE = "/platform/auth/recovery/initiate"
        private const val RESET = "/platform/auth/recovery/reset"
        private const val SUFFIX_LENGTH = 8
        private const val PASSWORD = "ValidPass!2468"
        private const val NEW_PASSWORD = "ChangedPass!1357"
        private const val NO_CONTENT = 204
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
    }
}
