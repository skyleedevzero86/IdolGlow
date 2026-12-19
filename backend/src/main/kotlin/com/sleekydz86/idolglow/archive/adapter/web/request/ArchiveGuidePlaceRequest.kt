package com.sleekydz86.idolglow.archive.adapter.web.request

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRules
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal

@Schema(description = "아카이브 안내 장소 등록/수정 요청")
data class ArchiveGuidePlaceRequest(
    @field:Schema(description = "종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY. 수정할 때는 바꿀 수 없음", example = "FOOD")
    val kind: String?,
    @field:Schema(description = "고유 이름. 영문자로 시작하는 영문자와 숫자 1~60자. 종류 안에서 하나뿐이고 수정할 때는 바꿀 수 없음")
    val code: String?,
    @field:Schema(description = "속한 지역의 고유 이름. AREA_SPOT 은 꼭 넣고 나머지는 넣지 않음")
    val parentCode: String?,
    @field:Schema(description = "분류. 앞뒤 공백을 뺀 40자 이하, 코드 포인트 기준")
    val category: String?,
    @field:Schema(description = "이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준")
    val name: String?,
    @field:Schema(description = "값. 0 이상 2,000,000,000 이하의 정수, 원")
    val price: BigDecimal?,
    @field:Schema(description = "평점. 0.0 이상 5.0 이하, 소수 첫째 자리까지", example = "4.8")
    val rating: BigDecimal?,
    @field:Schema(description = "후기 수. 0 이상 2,000,000,000 이하")
    val reviewCount: BigDecimal?,
    @field:Schema(description = "위도. -90 이상 90 이하, 소수 여섯째 자리까지. 경도와 함께 넣거나 함께 비움")
    val latitude: BigDecimal?,
    @field:Schema(description = "경도. -180 이상 180 이하, 소수 여섯째 자리까지")
    val longitude: BigDecimal?,
    @field:Schema(description = "이미지 주소 목록. 10개 이하, 각 500자 이하")
    val imageUrls: List<String>?,
    @field:Schema(description = "꼬리표 목록. 20개 이하, 영문자로 시작하는 영문자와 숫자, 겹치지 않음")
    val tags: List<String>?,
    @field:Schema(description = "보이는 순서. 0 이상 100,000 이하, 작은 수가 먼저")
    val displayOrder: BigDecimal?,
    @field:Schema(
        description = "등록할 때의 공개 상태. DRAFT, PUBLISHED, HIDDEN. 비우면 PUBLISHED. 수정할 때는 무시하고 상태 변경 API 를 씀",
        example = "DRAFT",
    )
    val status: String? = null,
) {
    fun toInput(): ArchiveGuidePlaceInput =
        ArchiveGuidePlaceInput(
            kind = kind,
            code = code,
            parentCode = parentCode,
            category = category,
            name = name,
            price = ArchiveGuidePlaceRules.whole(price, ArchiveGuidePlaceRules.MONEY_MAX),
            rating = rating,
            reviewCount = ArchiveGuidePlaceRules.wholeInt(reviewCount, ArchiveGuidePlaceRules.COUNT_MAX),
            latitude = latitude,
            longitude = longitude,
            imageUrls = imageUrls,
            tags = tags,
            displayOrder = ArchiveGuidePlaceRules.wholeInt(displayOrder, ArchiveGuidePlaceRules.ORDER_MAX),
            status = status,
        )
}
