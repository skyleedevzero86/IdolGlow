package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ProductJpaRepository : JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :productId")
    fun findByIdForUpdate(
        @Param("productId") productId: Long,
    ): Product?

    @Modifying
    @Query(
        value = "UPDATE products SET wish_count = wish_count + :delta WHERE id = :productId",
        nativeQuery = true,
    )
    fun addWishCount(
        productId: Long,
        delta: Long,
    ): Int

    @Modifying
    @Query(
        value =
            "UPDATE products SET review_count = review_count + :reviewCountDelta, " +
                "rating_sum = rating_sum + :ratingSumDelta WHERE id = :productId",
        nativeQuery = true,
    )
    fun addReviewAggregate(
        productId: Long,
        reviewCountDelta: Long,
        ratingSumDelta: Long,
    ): Int

    @Modifying
    @Query(
        value =
            "UPDATE products SET wish_count = wish_count - " +
                "(SELECT COUNT(*) FROM wishes w WHERE w.product_id = products.id AND w.user_id = :userId) " +
                "WHERE id IN (SELECT w2.product_id FROM wishes w2 WHERE w2.user_id = :userId)",
        nativeQuery = true,
    )
    fun subtractWishCountsOfUser(userId: Long): Int

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        value =
            "UPDATE products SET " +
                "review_count = (SELECT COUNT(*) FROM product_reviews r " +
                "WHERE r.product_id = products.id AND r.hidden_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM users u " +
                "WHERE u.id = r.user_id AND u.account_status = 'WITHDRAWN')), " +
                "rating_sum = (SELECT COALESCE(SUM(r.rating), 0) FROM product_reviews r " +
                "WHERE r.product_id = products.id AND r.hidden_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM users u " +
                "WHERE u.id = r.user_id AND u.account_status = 'WITHDRAWN')) " +
                "WHERE id IN (SELECT pr.product_id FROM product_reviews pr WHERE pr.user_id = :userId)",
        nativeQuery = true,
    )
    fun recountReviewAggregatesOfAuthor(userId: Long): Int
}
