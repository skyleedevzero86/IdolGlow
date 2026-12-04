package com.sleekydz86.idolglow.productpackage.wishcategory.infrastructure

import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategory
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryGroup
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryRepository
import org.springframework.stereotype.Repository

@Repository
class WishCategoryRepositoryImpl(
    private val jpaRepository: WishCategoryJpaRepository,
) : WishCategoryRepository {
    override fun saveAndFlush(category: WishCategory): WishCategory = jpaRepository.saveAndFlush(category)

    override fun findById(id: Long): WishCategory? = jpaRepository.findById(id).orElse(null)

    override fun findAllOrdered(): List<WishCategory> = jpaRepository.findAllOrdered()

    override fun findVisibleOrdered(): List<WishCategory> = jpaRepository.findVisibleOrdered()

    override fun existsNameInGroup(
        group: WishCategoryGroup,
        nameKey: String,
        excludeId: Long?,
    ): Boolean =
        if (excludeId == null) {
            jpaRepository.existsByGroupAndNameKey(group, nameKey)
        } else {
            jpaRepository.existsByGroupAndNameKeyAndIdNot(group, nameKey, excludeId)
        }
}
