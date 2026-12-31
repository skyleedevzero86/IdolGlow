package com.sleekydz86.idolglow.user.auth.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.user.auth.adapter.oauth.SocialLinkAuthorizationRequestResolver
import com.sleekydz86.idolglow.user.auth.adapter.oauth.SocialLinkIntentStore
import com.sleekydz86.idolglow.user.auth.adapter.web.dto.SocialLinkStartResponse
import com.sleekydz86.idolglow.user.auth.application.OAuthProviderAvailability
import com.sleekydz86.idolglow.user.auth.application.SocialLinkService
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "인증", description = "SNS 계정 연결 API")
@RestController
@RequestMapping("/auth/social-links")
class SocialLinkController(
    private val oAuthProviderAvailability: OAuthProviderAvailability,
    private val socialLinkService: SocialLinkService,
    private val socialLinkIntentStore: SocialLinkIntentStore,
) {
    @Operation(
        summary = "SNS 계정 연결 시작",
        description = "로그인한 회원이 SNS 계정 연결을 시작합니다. 받은 경로로 이동해 SNS 인증을 마치면 연결됩니다.",
    )
    @ApiResponse(responseCode = "200", description = "인증 시작 경로")
    @ApiResponse(responseCode = "400", description = "지원하지 않거나 설정이 없는 SNS")
    @ApiResponse(responseCode = "401", description = "로그인 필요")
    @ApiResponse(responseCode = "409", description = "이 SNS 의 다른 계정이 이미 연결됨")
    @PostMapping("/{provider}")
    fun start(
        @Parameter(hidden = true) @LoginUser userId: Long,
        @PathVariable provider: String,
        request: HttpServletRequest,
    ): ResponseEntity<SocialLinkStartResponse> {
        oAuthProviderAvailability.assertLoginAvailable(provider)
        val authProvider = AuthProvider.fromRegistrationId(provider)
        socialLinkService.assertLinkable(userId, authProvider)
        val ticket = socialLinkIntentStore.prepare(request, userId, authProvider)
        val path = "/oauth2/authorization/$provider?${SocialLinkAuthorizationRequestResolver.LINK_PARAMETER}=$ticket"
        return ResponseEntity.ok(SocialLinkStartResponse(path))
    }
}
