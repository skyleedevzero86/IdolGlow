package com.sleekydz86.idolglow.user.user.adapter.web

import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.user.auth.infrastructure.support.RefreshTokenCookieSupporter
import com.sleekydz86.idolglow.user.user.adapter.web.request.ChangePasswordRequest
import com.sleekydz86.idolglow.user.user.adapter.web.request.UpdateProfileRequest
import com.sleekydz86.idolglow.user.user.application.UserProfileImageService
import com.sleekydz86.idolglow.user.user.application.UserService
import com.sleekydz86.idolglow.user.user.application.UserWithdrawalService
import com.sleekydz86.idolglow.user.user.application.dto.GetUserLoginInfoResponse
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/users")
class UserController(
    private val userService: UserService,
    private val userProfileImageService: UserProfileImageService,
    private val authVerificationAuditService: AuthVerificationAuditService,
    private val userWithdrawalService: UserWithdrawalService,
    private val refreshTokenCookieSupporter: RefreshTokenCookieSupporter,
) : UserApi {
    @PatchMapping
    override fun updateProfile(
        @LoginUser userId: Long,
        @Valid @RequestBody request: UpdateProfileRequest,
    ): ResponseEntity<GetUserLoginInfoResponse> =
        ResponseEntity.ok(userService.updateProfile(userId, request.nickname, request.profileImageUrl))

    @PostMapping("/profile-image", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    override fun uploadProfileImage(
        @LoginUser userId: Long,
        @RequestPart("file") file: MultipartFile,
    ): ResponseEntity<GetUserLoginInfoResponse> {
        val url = userProfileImageService.uploadAndGetPublicUrl(userId, file)
        return ResponseEntity.ok(userService.updateProfile(userId, null, url))
    }

    @PatchMapping("/password")
    override fun changePassword(
        @LoginUser userId: Long,
        @Valid @RequestBody request: ChangePasswordRequest,
    ): ResponseEntity<Unit> {
        val changedFromTemporary = userService.changePassword(userId, request.currentPassword, request.newPassword)
        if (changedFromTemporary) {
            val user = userService.getUser(userId)
            authVerificationAuditService.log(
                verificationType = AuthVerificationAuditService.TYPE_PASSWORD_CHANGED,
                email = user.email,
                username = user.nickname,
                ipAddress = "unknown",
                success = true,
                detail = "password changed after temporary login",
            )
        }
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build()
    }

    @PostMapping("/withdraw")
    override fun withdraw(
        @LoginUser userId: Long,
        response: HttpServletResponse,
    ): ResponseEntity<Unit> {
        userWithdrawalService.withdraw(userId)
        refreshTokenCookieSupporter.expireAuthenticationCookies(response)
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build()
    }
}
