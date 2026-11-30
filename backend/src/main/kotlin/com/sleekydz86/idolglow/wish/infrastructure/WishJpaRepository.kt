package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.wish.domain.Wish
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface WishJpaRepository : JpaRepository<Wish, Long> {
    fun findByUserIdAndProductId(
        userId: Long,
        productId: Long,
    ): Wish?

    fun deleteByUserId(userId: Long)

    fun deleteByProductId(productId: Long)

    @Query("select w.product.id from Wish w where w.user.id = :userId and w.product.id in :productIds")
    fun findWishedProductIds(
        @Param("userId") userId: Long,
        @Param("productIds") productIds: Collection<Long>,
    ): List<Long>
}
