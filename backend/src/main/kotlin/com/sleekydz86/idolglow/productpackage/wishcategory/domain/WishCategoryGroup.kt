package com.sleekydz86.idolglow.productpackage.wishcategory.domain

enum class WishCategoryGroup {
    TRAVEL,
    BEAUTY,
    ;

    companion object {
        fun parse(raw: String?): WishCategoryGroup {
            val value = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("묶음은 TRAVEL, BEAUTY 중 하나여야 합니다. group=$raw")
        }
    }
}
