package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.config.AppMailProperties
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.platform.auth.config.PlatformAuthProperties
import com.sleekydz86.idolglow.subscription.application.port.out.OutboundMailPort
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder

@DisplayName("비밀번호 찾기")
class PasswordRecoveryServiceTest {
    private val userRepository = mockk<UserRepository>()
    private val passwordEncoder = BCryptPasswordEncoder()
    private val outboundMailPort = mockk<OutboundMailPort>(relaxed = true)
    private val appMailProperties = AppMailProperties(enabled = false)
    private val authVerificationAuditService = mockk<AuthVerificationAuditService>(relaxed = true)
    private val jwtProvider =
        JwtProvider(
            PlatformAuthProperties().apply {
                jwt.secret =
                    "defaultSecretKeyForPhase1TestsOnly123456789012345678901234567890123456789012345678901234567890"
            },
        )

    private lateinit var service: PasswordRecoveryService

    @BeforeEach
    fun setUp() {
        service =
            PasswordRecoveryService(
                userRepository = userRepository,
                passwordEncoder = passwordEncoder,
                jwtProvider = jwtProvider,
                outboundMailPort = outboundMailPort,
                appMailProperties = appMailProperties,
                authVerificationAuditService = authVerificationAuditService,
                passwordLoginLimiter = PasswordLoginLimiter(),
            )
    }

    @DisplayName("비밀번호가 일치하면 로그인 토큰을 발급한다")
    @Test
    fun issuesLoginTokenWhenPasswordMatches() {
        // given
        val rawPassword = "ValidPass!234"
        val user =
            User(
                id = 11L,
                email = "fan@example.com",
                nickname = Nickname.of("glowfan"),
                passwordHash = passwordEncoder.encode(rawPassword),
                role = UserRole.USER,
                accountStatus = UserAccountStatus.APPROVED,
            )
        every { userRepository.findByEmail("fan@example.com") } returns user
        every { userRepository.save(user) } returns user

        // when
        val result = service.loginWithPassword("fan@example.com", rawPassword)

        // then
        assertFalse(result.requirePasswordChange)
        assertTrue(result.token.accessToken.isNotBlank())
        assertTrue(jwtProvider.validateAccessToken(result.token.accessToken))
        verify(exactly = 1) { userRepository.save(user) }
    }

    @DisplayName("비밀번호가 틀리면 인증에 실패한다")
    @Test
    fun failsAuthenticationWhenPasswordMismatches() {
        // given
        val user =
            User(
                id = 11L,
                email = "fan@example.com",
                nickname = Nickname.of("glowfan"),
                passwordHash = passwordEncoder.encode("ValidPass!234"),
                role = UserRole.USER,
            )
        every { userRepository.findByEmail("fan@example.com") } returns user

        // when / then
        val exception =
            assertThrows(CustomException::class.java) {
                service.loginWithPassword("fan@example.com", "WrongPass!234")
            }
        assertEquals(AuthExceptionType.UNAUTHENTICATED, exception.getExceptionType())
    }

    @DisplayName("막힌 상태 회원은 비밀번호가 맞아도 상태별 오류로 거절하고 저장하지 않는다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "WITHDRAWN,ACCOUNT_WITHDRAWN",
        "SUSPENDED,ACCOUNT_SUSPENDED",
        "REJECTED,ACCOUNT_REJECTED",
    )
    fun blockedAccountIsRejectedAfterPasswordMatches(
        status: UserAccountStatus,
        expected: AuthExceptionType,
    ) {
        // given
        val rawPassword = "ValidPass!234"
        val user = blockedUser(status, rawPassword)
        every { userRepository.findByEmail("blocked@example.com") } returns user

        // when
        val exception =
            assertThrows(CustomException::class.java) {
                service.loginWithPassword("blocked@example.com", rawPassword)
            }

        // then
        assertEquals(expected, exception.getExceptionType())
        verify(exactly = 0) { userRepository.save(any()) }
    }

    @DisplayName("탈퇴한 회원도 비밀번호가 틀리면 계정 오류가 아니라 UNAUTHENTICATED 다")
    @Test
    fun blockedAccountWithWrongPasswordIsUnauthenticated() {
        // given
        val user = blockedUser(UserAccountStatus.WITHDRAWN, "ValidPass!234")
        every { userRepository.findByEmail("blocked@example.com") } returns user

        // when
        val exception =
            assertThrows(CustomException::class.java) {
                service.loginWithPassword("blocked@example.com", "WrongPass!234")
            }

        // then
        assertEquals(AuthExceptionType.UNAUTHENTICATED, exception.getExceptionType())
    }

    private fun blockedUser(
        status: UserAccountStatus,
        rawPassword: String,
    ) = User(
        id = 12L,
        email = "blocked@example.com",
        nickname = Nickname.of("blocked"),
        passwordHash = passwordEncoder.encode(rawPassword),
        role = UserRole.USER,
        accountStatus = status,
    )
}
