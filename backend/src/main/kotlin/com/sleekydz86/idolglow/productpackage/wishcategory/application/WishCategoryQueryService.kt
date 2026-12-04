package com.sleekydz86.idolglow.productpackage.wishcategory.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wishcategory.WishCategoryExceptionType
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryProductFilter
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryResponse
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategory
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryFilterType
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryGroup
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class WishCategoryQueryService(
    private val wishCategoryRepository: WishCategoryRepository,
) {
    fun findPublicCategories(): List<WishCategoryResponse> =
        wishCategoryRepository.findVisibleOrdered().map(WishCategoryResponse::from)

    fun findAllCategories(): List<WishCategoryResponse> =
        wishCategoryRepository.findAllOrdered().map(WishCategoryResponse::from)

    fun productFilter(
        categoryId: Long?,
        group: WishCategoryGroup?,
    ): WishCategoryProductFilter =
        when {
            categoryId != null -> filterOf(visibleCategory(categoryId))
            group != null -> groupFilter(group)
            else -> WishCategoryProductFilter.NONE
        }

    private fun visibleCategory(categoryId: Long): WishCategory =
        wishCategoryRepository.findById(categoryId)?.takeIf { it.visible }
            ?: throw CustomException(WishCategoryExceptionType.NOT_FOUND)

    private fun filterOf(category: WishCategory): WishCategoryProductFilter =
        when (category.filterType) {
            WishCategoryFilterType.TAG -> WishCategoryProductFilter(category.tagNames, eventOnly = false, hot = false)
            WishCategoryFilterType.EVENT_SALE -> WishCategoryProductFilter(null, eventOnly = true, hot = false)
            WishCategoryFilterType.HOT -> WishCategoryProductFilter(null, eventOnly = false, hot = true)
        }

    private fun groupFilter(group: WishCategoryGroup): WishCategoryProductFilter {
        val tags =
            wishCategoryRepository
                .findVisibleOrdered()
                .filter { it.group == group && it.filterType == WishCategoryFilterType.TAG }
                .flatMap { it.tagNames }
                .distinct()
        return WishCategoryProductFilter(tags, eventOnly = false, hot = false)
    }
}
