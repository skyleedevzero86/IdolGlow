package com.sleekydz86.idolglow.productpackage.wishcategory.application.dto

import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategory
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "WISH 분류 추가·수정 요청")
data class WishCategoryRequest(
    @field:Schema(description = "묶음 TRAVEL, BEAUTY", example = "TRAVEL")
    val group: String? = null,
    @field:Schema(description = "거르는 방식 TAG, EVENT_SALE, HOT", example = "TAG")
    val filterType: String? = null,
    @field:Schema(description = "한국어 이름, 앞뒤 공백을 뺀 1~30자", example = "색상 분석")
    val nameKo: String? = null,
    @field:Schema(description = "영어 이름, 비우면 한국어 이름을 보임", example = "Color analysis")
    val nameEn: String? = null,
    @field:Schema(description = "일본어 이름", example = "カラー分析")
    val nameJa: String? = null,
    @field:Schema(description = "중국어 이름", example = "色彩分析")
    val nameZh: String? = null,
    @field:Schema(description = "이을 상품 태그 1~20개, TAG 방식에서만 씀", example = "[\"색상 분석\", \"퍼스널컬러\"]")
    val tags: List<String>? = null,
    @field:Schema(description = "묶음 안 순서 0 이상", example = "10")
    val sortOrder: Int? = null,
    @field:Schema(description = "아이콘 주소, / 로 시작하는 경로 또는 https 주소", example = "/home-menu/beauty-color.png")
    val iconUrl: String? = null,
)

@Schema(description = "WISH 분류 공개 여부 변경 요청")
data class WishCategoryVisibilityRequest(
    @field:Schema(description = "공개 여부", example = "false")
    val visible: Boolean? = null,
)

@Schema(description = "WISH 분류")
data class WishCategoryResponse(
    @field:Schema(description = "분류 ID", example = "1")
    val id: Long,
    @field:Schema(description = "묶음", example = "TRAVEL")
    val group: String,
    @field:Schema(description = "거르는 방식", example = "TAG")
    val filterType: String,
    @field:Schema(description = "한국어 이름", example = "색상 분석")
    val nameKo: String,
    @field:Schema(description = "영어 이름")
    val nameEn: String?,
    @field:Schema(description = "일본어 이름")
    val nameJa: String?,
    @field:Schema(description = "중국어 이름")
    val nameZh: String?,
    @field:Schema(description = "이은 상품 태그")
    val tags: List<String>,
    @field:Schema(description = "묶음 안 순서", example = "10")
    val sortOrder: Int,
    @field:Schema(description = "공개 여부", example = "true")
    val visible: Boolean,
    @field:Schema(description = "아이콘 주소")
    val iconUrl: String?,
) {
    companion object {
        fun from(category: WishCategory): WishCategoryResponse =
            WishCategoryResponse(
                id = category.id,
                group = category.group.name,
                filterType = category.filterType.name,
                nameKo = category.nameKo,
                nameEn = category.nameEn,
                nameJa = category.nameJa,
                nameZh = category.nameZh,
                tags = category.tagNames,
                sortOrder = category.sortOrder,
                visible = category.visible,
                iconUrl = category.iconUrl,
            )
    }
}

data class WishCategoryProductFilter(
    val anyTags: List<String>?,
    val eventOnly: Boolean,
    val hot: Boolean,
) {
    companion object {
        val NONE = WishCategoryProductFilter(anyTags = null, eventOnly = false, hot = false)
    }
}
