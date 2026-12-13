package com.sleekydz86.idolglow.review.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.review.ProductReviewExceptionType
import com.sleekydz86.idolglow.image.application.ImageEventPublisher
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.product.application.ProductEventCalendar
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import com.sleekydz86.idolglow.review.application.dto.CreateProductReviewCommand
import com.sleekydz86.idolglow.review.application.dto.ReviewImageFile
import com.sleekydz86.idolglow.review.application.dto.UpdateProductReviewCommand
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.domain.ProductReviewRepository
import com.sleekydz86.idolglow.review.domain.ReviewContribution
import com.sleekydz86.idolglow.review.domain.ReviewRating
import com.sleekydz86.idolglow.user.user.application.ActiveAccountGuard
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Transactional
@Service
class ProductReviewCommandService(
    private val productRepository: ProductRepository,
    private val productReviewRepository: ProductReviewRepository,
    private val reservationRepository: ReservationRepository,
    private val imageEventPublisher: ImageEventPublisher,
    private val productAggregateCounter: ProductAggregateCounter,
    private val productEventCalendar: ProductEventCalendar,
    private val activeAccountGuard: ActiveAccountGuard,
) {
    fun createReview(
        command: CreateProductReviewCommand,
        images: List<ReviewImageFile> = emptyList(),
    ): ProductReview {
        activeAccountGuard.assertActive(command.userId)
        val product = loadProduct(command.productId)
        ensureNotReviewed(product.id, command.userId)

        val reservation =
            loadReservationForReview(
                reservationId = command.reservationId,
                productId = command.productId,
                userId = command.userId,
                today = productEventCalendar.today(),
            )
        if (productReviewRepository.existsByReservationId(reservation.id)) {
            throw CustomException(ProductReviewExceptionType.RESERVATION_ALREADY_USED)
        }

        val review =
            ProductReview.of(
                product = product,
                userId = command.userId,
                ratingScore = command.rating,
                content = command.content,
                reservationId = reservation.id,
            )

        productAggregateCounter.applyReviewChange(product.id, ReviewContribution.NONE, review.contribution())
        val productReview = productReviewRepository.save(review)
        storeImages(productReview.id, images)
        return productReview
    }

    private fun loadReservationForReview(
        reservationId: Long,
        productId: Long,
        userId: Long,
        today: LocalDate,
    ): Reservation {
        val r =
            reservationRepository.findByIdWithSlotAndProduct(reservationId)
                ?: throw EntityNotFoundException("예약을 찾을 수 없습니다: $reservationId")
        r.validateOwner(userId)
        rejectUnless(r.reservationSlot.product.id == productId, ProductReviewExceptionType.RESERVATION_MISMATCH)
        rejectUnless(r.status == ReservationStatus.BOOKED, ProductReviewExceptionType.RESERVATION_NOT_BOOKED)
        rejectUnless(r.visitDate.isBefore(today), ProductReviewExceptionType.BEFORE_VISIT)
        return r
    }

    private fun loadProduct(productId: Long): Product =
        productRepository.findById(productId)
            ?: throw EntityNotFoundException("상품을 찾을 수 없습니다: $productId")

    private fun ensureNotReviewed(
        productId: Long,
        userId: Long,
    ) {
        val existing = productReviewRepository.findByProductIdAndUserId(productId, userId)
        rejectUnless(existing == null, ProductReviewExceptionType.ALREADY_WRITTEN)
    }

    private fun rejectUnless(
        allowed: Boolean,
        rejection: ProductReviewExceptionType,
    ) {
        if (!allowed) throw CustomException(rejection)
    }

    fun updateReview(
        command: UpdateProductReviewCommand,
        images: List<ReviewImageFile>? = null,
    ): ProductReview {
        activeAccountGuard.assertActive(command.userId)
        val review = findProductByReviewId(command.reviewId)
        review.validateOwner(userId = command.userId, productId = command.productId)
        val before = review.contribution()
        review.changeReview(
            rating = ReviewRating.of(command.rating),
            content = command.content,
        )
        productAggregateCounter.applyReviewChange(command.productId, before, review.contribution())

        images?.let {
            deleteImages(review.id)
            storeImages(review.id, it)
        }
        return review
    }

    private fun findProductByReviewId(reviewId: Long) =
        productReviewRepository.findById(reviewId)
            ?: throw IllegalArgumentException("리뷰를 찾을 수 없습니다: $reviewId")

    fun deleteReview(
        productId: Long,
        reviewId: Long,
        userId: Long,
    ) {
        activeAccountGuard.assertActive(userId)
        val review = findProductByReviewId(reviewId)
        review.validateOwner(userId = userId, productId = productId)
        deleteImages(reviewId)
        productReviewRepository.delete(review)
        productAggregateCounter.applyReviewChange(productId, review.contribution(), ReviewContribution.NONE)
    }

    private fun storeImages(
        reviewId: Long,
        images: List<ReviewImageFile>,
    ) {
        images.forEach { image ->
            imageEventPublisher.publishCreate(
                aggregateType = ImageAggregateType.PRODUCT_REVIEW,
                aggregateId = reviewId,
                originalFilename = image.originalFilename,
                content = image.content,
                sortOrder = image.sortOrder,
            )
        }
    }

    private fun deleteImages(reviewId: Long) {
        imageEventPublisher.publishDelete(
            aggregateType = ImageAggregateType.PRODUCT_REVIEW,
            aggregateId = reviewId,
        )
    }
}
