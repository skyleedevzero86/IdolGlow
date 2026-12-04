package com.sleekydz86.idolglow.productpackage.wishcategory.infrastructure

import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategory
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryGroup
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface WishCategoryJpaRepository : JpaRepository<WishCategory, Long> {
    @EntityGraph(attributePaths = ["tags"])
    @Query("select c from WishCategory c order by c.group asc, c.sortOrder asc, c.id asc")
    fun findAllOrdered(): List<WishCategory>

    @EntityGraph(attributePaths = ["tags"])
    @Query("select c from WishCategory c where c.visible = true order by c.group asc, c.sortOrder asc, c.id asc")
    fun findVisibleOrdered(): List<WishCategory>

    fun existsByGroupAndNameKey(
        group: WishCategoryGroup,
        nameKey: String,
    ): Boolean

    fun existsByGroupAndNameKeyAndIdNot(
        group: WishCategoryGroup,
        nameKey: String,
        id: Long,
    ): Boolean
}
