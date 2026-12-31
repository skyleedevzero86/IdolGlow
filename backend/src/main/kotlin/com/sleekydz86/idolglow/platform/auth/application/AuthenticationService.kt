package com.sleekydz86.idolglow.platform.auth.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.platform.auth.application.dto.AuthenticatedUser
import com.sleekydz86.idolglow.platform.auth.application.dto.LoginRequest
import com.sleekydz86.idolglow.platform.auth.application.dto.RefreshTokenRequest
import com.sleekydz86.idolglow.platform.auth.application.dto.UserRegistrationRequest
import com.sleekydz86.idolglow.platform.auth.domain.JwtToken
import com.sleekydz86.idolglow.platform.auth.util.JwtTokenUtil
import com.sleekydz86.idolglow.platform.user.domain.PlatformUser
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserRole
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserStatus
import com.sleekydz86.idolglow.platform.user.domain.exception.AuthenticationFailedException
import com.sleekydz86.idolglow.platform.user.domain.exception.InvalidTokenException
import com.sleekydz86.idolglow.platform.user.domain.exception.UserAlreadyExistsException
import com.sleekydz86.idolglow.platform.user.domain.exception.UserNotFoundException
import com.sleekydz86.idolglow.platform.user.infrastructure.password.PasswordPolicyValidator
import com.sleekydz86.idolglow.platform.user.port.PlatformUserAccountPort
import com.sleekydz86.idolglow.user.auth.application.PasswordLoginLimiter
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@ConditionalOnProperty(prefix = "platform.auth", name = ["enabled"], havingValue = "true", matchIfMissing = true)
class AuthenticationService(
    private val authenticationManager: AuthenticationManager,
    private val jwtTokenUtil: JwtTokenUtil,
    private val userAccountPort: PlatformUserAccountPort,
    private val passwordEncoder: PasswordEncoder,
    private val passwordPolicyValidator: PasswordPolicyValidator,
    private val passwordLoginLimiter: PasswordLoginLimiter,
) {
    private val log = LoggerFactory.getLogger(AuthenticationService::class.java)

    @Transactional
    fun login(request: LoginRequest): JwtToken {
        val account =
            userAccountPort.findByEmail(request.email).map { it.email }.orElse(request.email.trim().lowercase())
        passwordLoginLimiter.acquire(account)
        try {
            val validationResult = passwordPolicyValidator.validate(request.password)
            if (!validationResult.valid) {
                log.warn("비밀번호 정책 검증 실패: {}", validationResult.errors)
                throw AuthenticationFailedException(request.email)
            }

            val authentication =
                authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken(request.email, request.password),
                )
            SecurityContextHolder.getContext().authentication = authentication

            val user =
                userAccountPort
                    .findByEmail(request.email)
                    .orElseThrow { UserNotFoundException(request.email) }

            val accessToken = jwtTokenUtil.generateAccessToken(request.email, user.role)
            val refreshToken = jwtTokenUtil.generateRefreshToken(request.email)

            updateLastLoginTime(request.email)
            passwordLoginLimiter.reset(account)

            log.info("로그인 성공: {}", request.email)

            return JwtToken
                .builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(LocalDateTime.now().plusSeconds(jwtTokenUtil.getAccessTokenExpirationMillis() / 1000))
                .build()
        } catch (e: Exception) {
            log.error("로그인 실패: {}", e.message, e)
            throw AuthenticationFailedException(request.email)
        }
    }

    @Transactional
    fun refresh(request: RefreshTokenRequest): JwtToken {
        log.debug("토큰 갱신 시도")
        try {
            if (!jwtTokenUtil.validateRefreshToken(request.refreshToken)) {
                log.warn("유효하지 않은 리프레시 토큰")
                throw InvalidTokenException("리프레시")
            }

            val email =
                jwtTokenUtil.getEmailFromRefreshToken(request.refreshToken)
                    ?: throw InvalidTokenException("리프레시")

            if (!userAccountPort.existsByEmail(email)) {
                log.warn("리프레시 토큰에 해당하는 사용자 없음: {}", email)
                throw InvalidTokenException("리프레시")
            }

            val user =
                userAccountPort
                    .findByEmail(email)
                    .orElseThrow { UserNotFoundException(email) }

            val newAccessToken = jwtTokenUtil.generateAccessToken(email, user.role)
            val newRefreshToken = jwtTokenUtil.generateRefreshToken(email)

            log.info("토큰 갱신 성공: {}", email)

            return JwtToken
                .builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .expiresIn(LocalDateTime.now().plusSeconds(jwtTokenUtil.getAccessTokenExpirationMillis() / 1000))
                .build()
        } catch (e: Exception) {
            log.error("토큰 갱신 실패: {}", e.message)
            throw InvalidTokenException("리프레시")
        }
    }

    @Transactional
    fun register(request: UserRegistrationRequest): AuthenticatedUser {
        val email = request.email.trim().lowercase()
        log.info("회원가입 시도: {}", email)

        if (userAccountPort.existsByEmail(email)) {
            log.warn("이미 등록된 이메일: {}", email)
            throw UserAlreadyExistsException(email)
        }

        val validationResult = passwordPolicyValidator.validate(request.password)
        if (!validationResult.valid) {
            log.warn("비밀번호 정책 검증 실패: {}", validationResult.errors)
            throw IllegalArgumentException(
                "비밀번호 정책을 만족하지 않습니다: " + validationResult.errors.joinToString(", "),
            )
        }

        val nicknameForDisplay: String =
            try {
                val rawNick = request.nickname?.trim()?.takeIf { it.isNotBlank() } ?: request.username.trim()
                Nickname.of(rawNick).value
            } catch (_: CustomException) {
                Nickname.defaultFromEmail(email).value
            }

        val user =
            PlatformUser
                .builder()
                .email(email)
                .password(requireNotNull(passwordEncoder.encode(request.password.trim())) { "비밀번호 인코딩에 실패했습니다." })
                .username(request.username.trim())
                .nickname(nicknameForDisplay)
                .role(PlatformUserRole.USER)
                .status(PlatformUserStatus.APPROVED)
                .passwordChangedAt(LocalDateTime.now())
                .build()

        val saved = userAccountPort.save(user)
        log.info("회원가입 완료: {} (id={})", email, saved.id)
        return AuthenticatedUser(email = saved.email, role = saved.role.name)
    }

    private fun updateLastLoginTime(email: String) {
        val opt = userAccountPort.findByEmail(email)
        if (opt.isPresent) {
            val user = opt.get()
            user.updateLastLoginAt(LocalDateTime.now())
            userAccountPort.save(user)
        }
    }

    @Transactional
    fun authenticate(
        email: String,
        password: String,
    ): JwtToken {
        try {
            val authentication =
                authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken(email, password),
                )

            val userDetails = authentication.principal as UserDetails
            val authority =
                userDetails.authorities.firstOrNull()?.authority
                    ?: throw IllegalArgumentException("권한 정보가 없습니다.")
            val roleName = if (authority.startsWith("ROLE_")) authority.substring("ROLE_".length) else authority
            val role = PlatformUserRole.valueOf(roleName)

            val accessToken = jwtTokenUtil.generateAccessToken(email, role)
            val refreshToken = jwtTokenUtil.generateRefreshToken(email)

            updateLastLoginTime(email)

            return JwtToken
                .builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .expiresIn(LocalDateTime.now().plusSeconds(jwtTokenUtil.getAccessTokenExpirationMillis() / 1000))
                .build()
        } catch (e: Exception) {
            log.error("인증 처리 실패: {}", email, e)
            throw AuthenticationFailedException(email)
        }
    }
}
