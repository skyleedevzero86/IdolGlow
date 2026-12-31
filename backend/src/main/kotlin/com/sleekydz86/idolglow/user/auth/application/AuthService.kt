package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.adapter.security.JwtTokenType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.auth.application.dto.TokenResponse
import com.sleekydz86.idolglow.user.auth.domain.UserOAuth
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.auth.domain.vo.OAuthAccountDetails
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val userOAuthRepository: UserOAuthRepository,
    private val jwtProvider: JwtProvider,
) {
    @Transactional(readOnly = true)
    fun isLinked(
        provider: AuthProvider,
        providerId: String,
    ): Boolean = userOAuthRepository.findByProviderAndProviderId(provider, providerId) != null

    @Transactional
    fun login(
        provider: AuthProvider,
        providerId: String,
        email: String,
        name: String? = null,
        picture: String? = null,
        accountDetails: OAuthAccountDetails? = null,
    ): TokenResponse {
        val oauthUser = userOAuthRepository.findByProviderAndProviderId(provider, providerId)
        oauthUser?.updateProfile(name = name, picture = picture)
        if (oauthUser != null && accountDetails != null) oauthUser.updateAccountDetails(accountDetails)

        val userId =
            oauthUser?.userId
                ?: signUp(email).id.also { newUserId ->
                    userOAuthRepository.save(
                        UserOAuth
                            .of(
                                userId = newUserId,
                                provider = provider,
                                providerId = providerId,
                                email = email,
                                profileName = name,
                                profileImageUrl = picture,
                            ).also { link -> accountDetails?.let(link::updateAccountDetails) },
                    )
                }
        val user =
            userRepository.findById(userId)
                ?: throw CustomException(AuthExceptionType.USER_NOT_FOUND)

        user.assertLoginAllowed()
        user.updateLastLoginTime()

        return jwtProvider.generateToken(user.id, user.role)
    }

    private fun signUp(rawEmail: String): User {
        val email = rawEmail.trim().lowercase()
        val existing = userRepository.findByEmail(email) ?: userRepository.findByEmail(rawEmail.trim())
        existing?.let { member ->
            member.assertLoginAllowed()
            throw CustomException(AuthExceptionType.SOCIAL_LINK_REQUIRED)
        }
        return saveNewMember(email)
    }

    private fun saveNewMember(email: String): User =
        try {
            userRepository.saveAndFlush(User.of(email = email))
        } catch (exception: DataIntegrityViolationException) {
            if (exception.message.orEmpty().contains(EMAIL_UNIQUE_INDEX, ignoreCase = true)) {
                throw CustomException(AuthExceptionType.SOCIAL_LINK_REQUIRED, cause = exception)
            }
            throw exception
        }

    @Transactional
    fun reissue(refreshToken: String): TokenResponse {
        if (refreshToken.isBlank()) {
            throw CustomException(AuthExceptionType.UNAUTHENTICATED)
        }

        if (!jwtProvider.validateRefreshToken(refreshToken)) {
            throw CustomException(AuthExceptionType.INVALID_REFRESH_TOKEN)
        }

        if (jwtProvider.getTokenType(refreshToken) != JwtTokenType.REFRESH) {
            throw CustomException(AuthExceptionType.INVALID_TOKEN_TYPE)
        }

        val userId = jwtProvider.getSubjectAsUserId(refreshToken)
        val user =
            userRepository.findById(userId)
                ?: throw CustomException(AuthExceptionType.USER_NOT_FOUND)

        user.assertLoginAllowed()
        return jwtProvider.generateToken(user.id, user.role)
    }

    companion object {
        private const val EMAIL_UNIQUE_INDEX = "uq_users_email"
    }
}
