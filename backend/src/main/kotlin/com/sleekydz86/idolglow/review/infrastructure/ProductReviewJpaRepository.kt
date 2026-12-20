package com.sleekydz86.idolglow.review.infrastructure

import com.sleekydz86.idolglow.review.domain.ProductReview
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ProductReviewJpaRepository :
    JpaRepository<ProductReview, Long>,
    JpaSpecificationExecutor<ProductReview> {
    @Query(
        """
        select r from ProductReview r
        where r.product.id = :productId
          and not exists (select u.id from User u where u.id = r.userId and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN)
        """,
    )
    fun findPublicByProductId(
        @Param("productId") productId: Long,
    ): List<ProductReview>

    @Query(
        """
        select r from ProductReview r
        where r.id = :reviewId
          and not exists (
            select u.id from User u
            where u.id = r.userId
              and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
          )
        """,
    )
    fun findPublicById(
        @Param("reviewId") reviewId: Long,
    ): ProductReview?

    @Query(
        """
        select count(u) > 0 from User u
        where u.id = :userId
          and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
        """,
    )
    fun isWithdrawnAuthor(
        @Param("userId") userId: Long,
    ): Boolean

    fun findByProductIdAndUserId(
        productId: Long,
        userId: Long,
    ): ProductReview?

    fun findAllByUserId(userId: Long): List<ProductReview>

    fun existsByReservationId(reservationId: Long): Boolean

    fun existsByProductId(productId: Long): Boolean
}
