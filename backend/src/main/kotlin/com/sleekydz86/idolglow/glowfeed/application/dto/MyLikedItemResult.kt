package com.sleekydz86.idolglow.glowfeed.application.dto

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "내가 좋아요한 콘텐츠 한 줄")
data class MyLikedItemResult(
    @field:Schema(description = "좋아요 대상 종류", example = "ARTICLE")
    val targetType: String,
    @field:Schema(description = "좋아요 대상 키", example = "vol-3/seongsu")
    val targetKey: String,
    @field:Schema(description = "제목", example = "성수 팝업 트렌드")
    val title: String,
    @field:Schema(description = "상세 화면 경로", example = "/glow?tab=trend&issue=vol-3&article=seongsu")
    val path: String,
    @field:Schema(description = "대표 이미지. 없으면 null")
    val imageUrl: String?,
)
