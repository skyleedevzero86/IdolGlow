package com.sleekydz86.idolglow.productpackage.wishcategory.domain

enum class WishCategoryFilterType {
    TAG,
    EVENT_SALE,
    HOT,
    ;

    companion object {
        fun parse(raw: String?): WishCategoryFilterType {
            val value = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("거르는 방식은 TAG, EVENT_SALE, HOT 중 하나여야 합니다. filterType=$raw")
        }
    }
}
