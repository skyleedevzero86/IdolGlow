package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.adapter.security.JwtTokenType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.auth.domain.UserOAuth
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

@DisplayName("막힌 상태 회원의 로그인 차단")
class AccountLoginGuardTest {
    private val userRepository = mockk<UserRepository>()
    private val userOAuthRepository = mockk<UserOAuthRepository>()
    private val jwtProvider = mockk<JwtProvider>()
    private val authService = AuthService(userRepository, userOAuthRepository, jwtProvider)

    private fun userIn(status: UserAccountStatus) =
        User(id = 3L, email = "b@test.com", nickname = Nickname.of("blocked"), accountStatus = status)

    @DisplayName("L3·N2 막힌 상태 회원의 로그인 연장은 상태별 오류로 거절하고 토큰을 만들지 않는다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "WITHDRAWN,ACCOUNT_WITHDRAWN",
        "SUSPENDED,ACCOUNT_SUSPENDED",
        "REJECTED,ACCOUNT_REJECTED",
    )
    fun reissueIsRejected(
        status: UserAccountStatus,
        expected: AuthExceptionType,
    ) {
        // given
        every { jwtProvider.validateRefreshToken("refresh") } returns true
        every { jwtProvider.getTokenType("refresh") } returns JwtTokenType.REFRESH
        every { jwtProvider.getSubjectAsUserId("refresh") } returns 3L
        every { userRepository.findById(3L) } returns userIn(status)

        // when
        val thrown = assertThrows(CustomException::class.java) { authService.reissue("refresh") }

        // then
        assertEquals(expected, thrown.getExceptionType())
        assertEquals(403, thrown.getExceptionType().httpStatusCode)
        verify(exactly = 0) { jwtProvider.generateToken(any(), any()) }
    }

    @DisplayName("L1·N4 막힌 상태 회원에 이어진 소셜 계정의 로그인은 상태별 오류로 거절하고 토큰을 만들지 않는다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "WITHDRAWN,ACCOUNT_WITHDRAWN",
        "SUSPENDED,ACCOUNT_SUSPENDED",
        "REJECTED,ACCOUNT_REJECTED",
    )
    fun socialLoginIsRejected(
        status: UserAccountStatus,
        expected: AuthExceptionType,
    ) {
        // given
        val link =
            UserOAuth.of(
                userId = 3L,
                provider = AuthProvider.GOOGLE,
                providerId = "g-1",
                email = "b@test.com",
                profileName = null,
                profileImageUrl = null,
            )
        every { userOAuthRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, "g-1") } returns link
        every { userRepository.findById(3L) } returns userIn(status)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                authService.login(AuthProvider.GOOGLE, "g-1", "b@test.com")
            }

        // then
        assertEquals(expected, thrown.getExceptionType())
        verify(exactly = 0) { jwtProvider.generateToken(any(), any()) }
    }

    @DisplayName("N4 이어진 소셜 계정이 없어도 이메일이 막힌 회원의 것이면 새 회원을 만들지 않고 거절한다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "WITHDRAWN,ACCOUNT_WITHDRAWN",
        "SUSPENDED,ACCOUNT_SUSPENDED",
        "REJECTED,ACCOUNT_REJECTED",
    )
    fun emailOfBlockedMemberIsRejected(
        status: UserAccountStatus,
        expected: AuthExceptionType,
    ) {
        // given
        every { userOAuthRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, "g-new") } returns null
        every { userRepository.findByEmail("b@test.com") } returns userIn(status)
        every { userOAuthRepository.save(any()) } answers { firstArg() }
        every { userRepository.findById(3L) } returns userIn(status)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                authService.login(AuthProvider.GOOGLE, "g-new", "b@test.com")
            }

        // then
        assertEquals(expected, thrown.getExceptionType())
        verify(exactly = 0) { userRepository.saveAndFlush(any()) }
        verify(exactly = 0) { jwtProvider.generateToken(any(), any()) }
    }

    @DisplayName("N7 승인 대기와 사용 상태는 로그인 검사를 통과한다")
    @ParameterizedTest
    @EnumSource(value = UserAccountStatus::class, names = ["PENDING", "APPROVED"])
    fun openStatusesPass(status: UserAccountStatus) {
        // given
        val user = userIn(status)

        // when
        val check = { user.assertLoginAllowed() }

        // then
        assertDoesNotThrow(check)
    }
}
