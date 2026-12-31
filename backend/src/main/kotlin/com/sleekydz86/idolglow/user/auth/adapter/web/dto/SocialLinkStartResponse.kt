package com.sleekydz86.idolglow.user.auth.adapter.web.dto

import io.swagger.v3.oas.annotations.media.Schema

data class SocialLinkStartResponse(
    @Schema(description = "브라우저를 옮길 SNS 인증 시작 경로. 같은 브라우저에서 10분 안에 한 번만 쓸 수 있습니다.")
    val authorizationPath: String,
)
