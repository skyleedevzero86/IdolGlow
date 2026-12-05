package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.global.config.AppMailProperties
import com.sleekydz86.idolglow.subscription.application.port.out.OutboundMailPort
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationStatus
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationToken
import com.sleekydz86.idolglow.user.auth.infrastructure.SignupVerificationTokenRepository
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationType
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.LocalDateTime

@DisplayName("가입 확인 링크와 회원 상태")
class SignupAccountConfirmStatusTest {
    private val tokenRepository = mockk<SignupVerificationTokenRepository>()
    private val userRepository = mockk<UserRepository>()
    private val service =
        SignupVerificationService(
            tokenRepository,
            userRepository,
            mockk<OutboundMailPort>(relaxed = true),
            AppMailProperties(enabled = false),
            mockk<AuthVerificationAuditService>(relaxed = true),
        )

    private fun pendingToken(): SignupVerificationToken {
        val now = LocalDateTime.now()
        return SignupVerificationToken(
            token = "confirm-token",
            type = SignupVerificationType.ACCOUNT_CONFIRM,
            email = "c@test.com",
            userId = 21L,
            status = SignupVerificationStatus.PENDING,
            requestedIp = "127.0.0.1",
            expiresAt = now.plusMinutes(5),
            createdAt = now,
        )
    }

    private fun stored(status: UserAccountStatus): User {
        val user = User(id = 21L, email = "c@test.com", nickname = Nickname.of("confirm"), accountStatus = status)
        every { userRepository.findById(21L) } returns user
        every { userRepository.save(any()) } answers { firstArg() }
        return user
    }

    @DisplayName("S2 막힌 상태 회원이 가입 확인 링크를 눌러도 사용 상태로 되돌아가지 않는다")
    @ParameterizedTest
    @EnumSource(value = UserAccountStatus::class, names = ["WITHDRAWN", "SUSPENDED", "REJECTED"])
    fun blockedMemberIsNotReapprovedByConfirmLink(status: UserAccountStatus) {
        // given
        val token = pendingToken()
        val user = stored(status)
        every { tokenRepository.findByToken("confirm-token") } returns token

        // when
        val accepted = service.confirmPostSignupAccount("confirm-token", "confirm", "127.0.0.1")

        // then
        assertFalse(accepted)
        assertEquals(status, user.accountStatus)
        assertEquals(SignupVerificationStatus.PENDING, token.status)
        verify(exactly = 0) { userRepository.save(any()) }
    }

    @DisplayName("S2 승인 대기와 사용 상태 회원은 가입 확인 링크로 사용 상태가 된다")
    @ParameterizedTest
    @EnumSource(value = UserAccountStatus::class, names = ["PENDING", "APPROVED"])
    fun openMemberIsApprovedByConfirmLink(status: UserAccountStatus) {
        // given
        val token = pendingToken()
        val user = stored(status)
        every { tokenRepository.findByToken("confirm-token") } returns token

        // when
        val accepted = service.confirmPostSignupAccount("confirm-token", "confirm", "127.0.0.1")

        // then
        assertTrue(accepted)
        assertEquals(UserAccountStatus.APPROVED, user.accountStatus)
        assertEquals(SignupVerificationStatus.USED, token.status)
    }
}
