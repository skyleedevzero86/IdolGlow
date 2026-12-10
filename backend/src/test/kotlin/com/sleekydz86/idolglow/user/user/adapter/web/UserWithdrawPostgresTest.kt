package com.sleekydz86.idolglow.user.user.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("본인 탈퇴 API")
class UserWithdrawPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
    }

    private fun persist(
        role: UserRole = UserRole.USER,
        status: UserAccountStatus = UserAccountStatus.APPROVED,
    ): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        return userRepository.save(
            User(email = "w$token@test.com", nickname = Nickname.of("w$token"), role = role, accountStatus = status),
        )
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    @DisplayName("W5 토큰 없이 탈퇴를 요청하면 401 UNAUTHENTICATED 다")
    @Test
    fun withdrawRequiresLogin() {
        // given
        val request = post("/users/withdraw")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
        assertEquals(UNAUTHORIZED, result.andReturn().response.status)
    }

    @DisplayName("W2·W5 사용 상태 회원이 탈퇴하면 204 이고 저장된 상태가 WITHDRAWN 이며 로그인 쿠키를 지운다")
    @Test
    fun withdrawStoresStatusAndClearsCookies() {
        // given
        val user = persist()

        // when
        val response =
            mockMvc
                .perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andReturn()
                .response

        // then
        assertEquals(NO_CONTENT, response.status)
        assertEquals(UserAccountStatus.WITHDRAWN, userRepository.findById(user.id)?.accountStatus)
        val cookies = response.getHeaders(HttpHeaders.SET_COOKIE)
        assertTrue(cookies.any { it.startsWith("refreshToken=;") && it.contains("Max-Age=0") })
    }

    @DisplayName("W9 탈퇴한 회원이 남은 토큰으로 다시 요청해도 204 이고 상태는 WITHDRAWN 그대로다")
    @Test
    fun repeatedWithdrawIsIdempotent() {
        // given
        val user = persist()
        val token = bearer(user)
        mockMvc.perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, token))

        // when
        val status =
            mockMvc
                .perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, token))
                .andReturn()
                .response.status

        // then
        assertEquals(NO_CONTENT, status)
        assertEquals(UserAccountStatus.WITHDRAWN, userRepository.findById(user.id)?.accountStatus)
    }

    @DisplayName("S5 정지 상태 회원의 탈퇴 요청은 409 ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED 이고 상태는 그대로다")
    @Test
    fun suspendedMemberGetsConflict() {
        // given
        val user = persist(status = UserAccountStatus.SUSPENDED)

        // when
        val result = mockMvc.perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(user)))

        // then
        result.andExpect(jsonPath("$.errorCode").value("ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED"))
        assertEquals(CONFLICT, result.andReturn().response.status)
        assertEquals(UserAccountStatus.SUSPENDED, userRepository.findById(user.id)?.accountStatus)
    }

    @DisplayName("L3 탈퇴한 회원의 로그인 연장은 403 ACCOUNT_WITHDRAWN 이고 로그인 쿠키를 지운다")
    @Test
    fun reissueIsBlockedAfterWithdraw() {
        // given
        val user = persist(status = UserAccountStatus.WITHDRAWN)
        val refresh = jwtProvider.generateToken(user.id, user.role).refreshToken
        val request =
            post("/auth/reissue")
                .cookie(
                    jakarta.servlet.http.Cookie("refreshToken", refresh),
                    jakarta.servlet.http.Cookie("refreshCsrfToken", "csrf-value"),
                ).header("X-Refresh-CSRF", "csrf-value")
                .contentType(MediaType.APPLICATION_JSON)

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(jsonPath("$.errorCode").value("ACCOUNT_WITHDRAWN"))
        val response = result.andReturn().response
        assertEquals(FORBIDDEN, response.status)
        assertTrue(
            response.getHeaders(HttpHeaders.SET_COOKIE).any {
                it.startsWith("refreshToken=;") && it.contains("Max-Age=0")
            },
        )
    }

    @DisplayName("W10·G3 사용 상태 관리자가 한 명뿐이면 그 관리자의 탈퇴는 409 WITHDRAW_BLOCKED_LAST_ADMIN 이고 상태는 그대로다")
    @Test
    fun lastActiveAdminGetsConflict() {
        // given
        val admin = persist(role = UserRole.ADMIN)
        val suspended = suspendOtherActiveAdmins(admin.id)

        // when
        val result =
            try {
                mockMvc.perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
            } finally {
                reapprove(suspended)
            }

        // then
        result.andExpect(jsonPath("$.errorCode").value("WITHDRAW_BLOCKED_LAST_ADMIN"))
        assertEquals(CONFLICT, result.andReturn().response.status)
        assertEquals(UserAccountStatus.APPROVED, userRepository.findById(admin.id)?.accountStatus)
    }

    @DisplayName("G3 사용 상태 관리자가 둘이면 그중 한 명은 탈퇴할 수 있다")
    @Test
    fun adminCanWithdrawWhenAnotherActiveAdminExists() {
        // given
        val admin = persist(role = UserRole.ADMIN)
        persist(role = UserRole.ADMIN)

        // when
        val status =
            mockMvc
                .perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andReturn()
                .response.status

        // then
        assertEquals(NO_CONTENT, status)
        assertEquals(UserAccountStatus.WITHDRAWN, userRepository.findById(admin.id)?.accountStatus)
    }

    private fun suspendOtherActiveAdmins(keepId: Long): List<Long> {
        val suspended = mutableListOf<Long>()
        while (true) {
            val others =
                userRepository
                    .findAllByAdminSearch(null, UserRole.ADMIN, UserAccountStatus.APPROVED, 0, ADMIN_PAGE)
                    .items
                    .filter { it.id != keepId }
            if (others.isEmpty()) return suspended
            others.forEach {
                it.changeAccountStatus(UserAccountStatus.SUSPENDED)
                userRepository.save(it)
                suspended += it.id
            }
        }
    }

    private fun reapprove(userIds: List<Long>) {
        userIds.mapNotNull(userRepository::findById).forEach {
            it.changeAccountStatus(UserAccountStatus.APPROVED)
            userRepository.save(it)
        }
    }

    companion object {
        private const val ADMIN_PAGE = 50
        private const val NO_CONTENT = 204
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
        private const val CONFLICT = 409
    }
}
