package com.sleekydz86.idolglow.review.infrastructure

import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.domain.ProductReviewRepository
import org.springframework.stereotype.Repository

@Repository
class ProductReviewRepositoryImpl(
    private val productReviewJpaRepository: ProductReviewJpaRepository,
) : ProductReviewRepository {
    override fun save(review: ProductReview): ProductReview = productReviewJpaRepository.save(review)

    override fun findById(reviewId: Long): ProductReview? = productReviewJpaRepository.findById(reviewId).orElse(null)

    override fun findPublicById(reviewId: Long): ProductReview? = productReviewJpaRepository.findPublicById(reviewId)

    override fun findByProductId(productId: Long): List<ProductReview> =
        productReviewJpaRepository.findPublicByProductId(productId)

    override fun findByProductIdAndUserId(
        productId: Long,
        userId: Long,
    ): ProductReview? = productReviewJpaRepository.findByProductIdAndUserId(productId, userId)

    override fun findByUserId(userId: Long): List<ProductReview> = productReviewJpaRepository.findAllByUserId(userId)

    override fun existsByReservationId(reservationId: Long): Boolean =
        productReviewJpaRepository.existsByReservationId(reservationId)

    override fun existsByProductId(productId: Long): Boolean = productReviewJpaRepository.existsByProductId(productId)

    override fun delete(review: ProductReview) = productReviewJpaRepository.delete(review)
}
