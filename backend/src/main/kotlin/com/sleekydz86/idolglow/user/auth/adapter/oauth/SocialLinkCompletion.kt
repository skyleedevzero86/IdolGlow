package com.sleekydz86.idolglow.user.auth.adapter.oauth

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.adapter.security.JwtTokenType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.auth.application.SocialLinkService
import com.sleekydz86.idolglow.user.auth.application.userInfo.OAuth2UserInfo
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.auth.infrastructure.support.RefreshTokenCookieSupporter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class SocialLinkCompletion(
    private val intentStore: SocialLinkIntentStore,
    private val socialLinkService: SocialLinkService,
    private val jwtProvider: JwtProvider,
    @Value("\${app.oauth2.redirect-uri}") private val redirectUri: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun completeIfRequested(
        request: HttpServletRequest,
        response: HttpServletResponse,
        provider: AuthProvider,
        attributes: Map<String, Any>,
    ): Boolean {
        val intent = intentStore.take(request) ?: return false
        val usable = intent.isUsable(provider, Instant.now()) && isLoggedInAs(request, intent.userId)
        val result = if (usable) link(intent, provider, attributes) else RESULT_EXPIRED
        response.sendRedirect(resultUri(result))
        return true
    }

    fun failIfRequested(
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): Boolean {
        intentStore.take(request) ?: return false
        response.sendRedirect(resultUri(RESULT_FAILED))
        return true
    }

    private fun isLoggedInAs(
        request: HttpServletRequest,
        userId: Long,
    ): Boolean {
        val refreshToken =
            request.cookies
                ?.firstOrNull { it.name == RefreshTokenCookieSupporter.REFRESH_TOKEN_COOKIE }
                ?.value
                ?: return false
        return jwtProvider.validateRefreshToken(refreshToken) &&
            jwtProvider.getTokenType(refreshToken) == JwtTokenType.REFRESH &&
            jwtProvider.getSubjectAsUserId(refreshToken) == userId
    }

    private fun link(
        intent: SocialLinkIntent,
        provider: AuthProvider,
        attributes: Map<String, Any>,
    ): String =
        try {
            socialLinkService.link(intent.userId, provider, OAuth2UserInfo.of(provider, attributes))
            RESULT_LINKED
        } catch (exception: CustomException) {
            val result = LINK_ERRORS[exception.getExceptionType()] ?: RESULT_FAILED
            log.warn("SNS 계정 연결 거절 userId={} provider={} reason={}", intent.userId, provider, result, exception)
            result
        }

    private fun resultUri(result: String): String {
        val base = redirectUri.trim()
        val separator = if (base.contains("?")) "&" else "?"
        return "$base${separator}social_link=$result"
    }

    companion object {
        private const val RESULT_LINKED = "linked"
        private const val RESULT_FAILED = "failed"
        private const val RESULT_EXPIRED = "expired"
        private val LINK_ERRORS =
            mapOf(
                AuthExceptionType.SOCIAL_ACCOUNT_ALREADY_LINKED to "account_taken",
                AuthExceptionType.SOCIAL_PROVIDER_ALREADY_LINKED to "provider_taken",
                AuthExceptionType.KAKAO_EMAIL_REQUIRED to "email_required",
                AuthExceptionType.NAVER_EMAIL_REQUIRED to "email_required",
            )
    }
}
