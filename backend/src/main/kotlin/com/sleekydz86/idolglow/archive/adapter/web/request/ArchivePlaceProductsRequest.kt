package com.sleekydz86.idolglow.archive.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "안내 장소 연결 상품 바꾸기 요청. 넣은 목록이 곧 결과")
data class ArchivePlaceProductsRequest(
    @field:Schema(description = "상품 아이디 목록. 0~5개, 겹치지 않음, 순서대로 보임")
    val productIds: List<Long>?,
)
