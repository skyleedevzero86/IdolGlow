package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.auth.application.userInfo.KakaoUserInfo
import com.sleekydz86.idolglow.user.auth.application.userInfo.NaverUserInfo
import com.sleekydz86.idolglow.user.auth.application.userInfo.OAuth2UserInfo
import com.sleekydz86.idolglow.user.auth.domain.UserOAuth
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserLockRepository
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class SocialLinkService(
    private val userRepository: UserRepository,
    private val userLockRepository: UserLockRepository,
    private val userOAuthRepository: UserOAuthRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun assertLinkable(
        userId: Long,
        provider: AuthProvider,
    ) {
        assertActive(userRepository.findById(userId))
        assertProviderFree(userId, provider)
    }

    private fun assertProviderFree(
        userId: Long,
        provider: AuthProvider,
    ) {
        if (userOAuthRepository.findAllByUserId(userId).any { it.provider == provider }) {
            throw CustomException(AuthExceptionType.SOCIAL_PROVIDER_ALREADY_LINKED)
        }
    }

    @Transactional
    fun link(
        userId: Long,
        provider: AuthProvider,
        userInfo: OAuth2UserInfo,
    ) {
        assertActive(userLockRepository.findByIdForUpdate(userId))
        val linked = userOAuthRepository.findByProviderAndProviderId(provider, userInfo.id)
        if (linked?.userId == userId) return
        if (linked != null) throw CustomException(AuthExceptionType.SOCIAL_ACCOUNT_ALREADY_LINKED)
        assertProviderFree(userId, provider)
        saveLink(newLink(userId, provider, userInfo))
        log.info("회원이 SNS 계정을 연결했습니다. userId={} provider={}", userId, provider)
    }

    private fun saveLink(link: UserOAuth) {
        try {
            userOAuthRepository.save(link)
        } catch (exception: DataIntegrityViolationException) {
            if (exception.message.orEmpty().contains(ACCOUNT_UNIQUE_CONSTRAINT, ignoreCase = true)) {
                throw CustomException(AuthExceptionType.SOCIAL_ACCOUNT_ALREADY_LINKED, cause = exception)
            }
            throw exception
        }
    }

    private fun assertActive(member: User?) {
        if (member == null) throw CustomException(AuthExceptionType.USER_NOT_FOUND)
        member.assertLoginAllowed()
    }

    private fun newLink(
        userId: Long,
        provider: AuthProvider,
        userInfo: OAuth2UserInfo,
    ): UserOAuth {
        val link =
            UserOAuth.of(
                userId = userId,
                provider = provider,
                providerId = userInfo.id,
                email = usableEmail(userInfo),
                profileName = userInfo.name,
                profileImageUrl = userInfo.picture,
            )
        (userInfo as? NaverUserInfo)?.accountDetails?.let(link::updateAccountDetails)
        return link
    }

    private fun usableEmail(userInfo: OAuth2UserInfo): String =
        when (userInfo) {
            is KakaoUserInfo ->
                userInfo.usableEmail ?: throw CustomException(AuthExceptionType.KAKAO_EMAIL_REQUIRED)
            is NaverUserInfo ->
                userInfo.usableEmail ?: throw CustomException(AuthExceptionType.NAVER_EMAIL_REQUIRED)
            else -> userInfo.email
        }

    companion object {
        private const val ACCOUNT_UNIQUE_CONSTRAINT = "uk_user_oauths_provider_provider_id"
    }
}
