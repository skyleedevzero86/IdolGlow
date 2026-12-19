package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.global.config.AppMailProperties
import com.sleekydz86.idolglow.subscription.application.port.out.OutboundMailPort
import com.sleekydz86.idolglow.user.auth.domain.SignupVerificationToken
import com.sleekydz86.idolglow.user.auth.infrastructure.SignupVerificationTokenRepository
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("가입 인증 메일 발송 스위치")
class SignupVerificationMailSwitchTest {
    private val tokenRepository = mockk<SignupVerificationTokenRepository>()
    private val outboundMailPort = mockk<OutboundMailPort>(relaxed = true)

    private fun serviceWith(properties: AppMailProperties): SignupVerificationService {
        every { tokenRepository.save(any<SignupVerificationToken>()) } answers { firstArg() }
        return SignupVerificationService(
            tokenRepository,
            mockk<UserRepository>(),
            outboundMailPort,
            properties,
            mockk<AuthVerificationAuditService>(relaxed = true),
        )
    }

    @DisplayName("설정을 따로 주지 않으면 메일 기능은 꺼져 있다")
    @Test
    fun mailIsOffByDefault() {
        // given
        val properties = AppMailProperties()

        // when
        val enabled = properties.enabled

        // then
        assertFalse(enabled)
    }

    @DisplayName("기본 설정에서는 인증 메일을 요청해도 실제 발송 포트를 부르지 않고 토큰만 남긴다")
    @Test
    fun defaultSettingsDoNotSendVerificationMail() {
        // given
        val service = serviceWith(AppMailProperties())

        // when
        service.requestSignupEmailVerification("dummy@example.test", "127.0.0.1", "http://localhost:8080")

        // then
        verify(exactly = 0) { outboundMailPort.send(any()) }
        verify(exactly = 1) { tokenRepository.save(any<SignupVerificationToken>()) }
    }

    @DisplayName("메일을 명시적으로 켜면 인증 메일을 한 번 발송한다")
    @Test
    fun explicitlyEnabledSendsVerificationMailOnce() {
        // given
        val service = serviceWith(AppMailProperties(enabled = true))

        // when
        service.requestSignupEmailVerification("real@example.test", "127.0.0.1", "http://localhost:8080")

        // then
        verify(exactly = 1) { outboundMailPort.send(any()) }
    }
}
