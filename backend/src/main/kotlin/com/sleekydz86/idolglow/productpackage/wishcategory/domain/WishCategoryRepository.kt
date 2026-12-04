package com.sleekydz86.idolglow.productpackage.wishcategory.domain

interface WishCategoryRepository {
    fun saveAndFlush(category: WishCategory): WishCategory

    fun findById(id: Long): WishCategory?

    fun findAllOrdered(): List<WishCategory>

    fun findVisibleOrdered(): List<WishCategory>

    fun existsNameInGroup(
        group: WishCategoryGroup,
        nameKey: String,
        excludeId: Long?,
    ): Boolean
}
