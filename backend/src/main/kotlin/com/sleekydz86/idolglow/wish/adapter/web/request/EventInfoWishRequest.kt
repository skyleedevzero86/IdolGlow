package com.sleekydz86.idolglow.wish.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "공연 찜 켜기 본문. 끌 때는 보지 않음")
data class EventInfoWishRequest(
    @field:Schema(description = "공연 제목. 앞뒤 공백을 뺀 1~200자", example = "뮤지컬 라이온 킹")
    val title: String? = null,
    @field:Schema(description = "대표 이미지 주소. http·https 500자 이하가 아니면 비움")
    val imageUrl: String? = null,
    @field:Schema(description = "시작일 yyyyMMdd 또는 yyyy-MM-dd", example = "20261201")
    val startDate: String? = null,
    @field:Schema(description = "종료일 yyyyMMdd 또는 yyyy-MM-dd. 이 날까지 진행 중", example = "20261231")
    val endDate: String? = null,
)
