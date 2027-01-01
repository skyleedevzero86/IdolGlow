package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.admin.application.dto.AdminProductReviewPageResult
import com.sleekydz86.idolglow.admin.application.dto.AdminProductReviewSummaryResult
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.image.domain.ImageRepository
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.review.application.applyReviewChange
import com.sleekydz86.idolglow.review.application.dto.ProductReviewImageResponse
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.domain.ReviewContribution
import com.sleekydz86.idolglow.review.infrastructure.ProductReviewJpaRepository
import jakarta.persistence.EntityNotFoundException
import jakarta.persistence.criteria.JoinType
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class AdminProductReviewService(
    private val productReviewJpaRepository: ProductReviewJpaRepository,
    private val imageRepository: ImageRepository,
    private val adminAuditService: AdminAuditService,
    private val productAggregateCounter: ProductAggregateCounter,
) {
    fun findReviews(
        keyword: String?,
        visibility: AdminReviewVisibilityFilter,
        page: Int,
        size: Int,
    ): AdminProductReviewPageResult {
        val resolvedPage = page.coerceAtLeast(1)
        val resolvedSize = size.coerceIn(1, 50)
        val spec = buildSpec(keyword, visibility)
        val pageable =
            PageRequest.of(
                resolvedPage - 1,
                resolvedSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"),
            )
        val result = productReviewJpaRepository.findAll(spec, pageable)
        val reviewIds = result.content.map { it.id }
        val images = imageRepository.findByAggregates(ImageAggregateType.PRODUCT_REVIEW, reviewIds)
        val imageMap = images.groupBy { it.aggregateId }

        val items =
            result.content.map { review ->
                toSummary(
                    review,
                    imageMap[review.id].orEmpty().map { ProductReviewImageResponse.from(it) },
                )
            }

        val totalPages =
            when {
                result.totalElements == 0L -> 1
                else -> result.totalPages.coerceAtLeast(1)
            }

        return AdminProductReviewPageResult(
            reviews = items,
            page = resolvedPage,
            size = resolvedSize,
            totalElements = result.totalElements,
            totalPages = totalPages,
            hasNext = result.hasNext(),
        )
    }

    @Transactional
    fun hideReview(
        reviewId: Long,
        reason: String?,
    ): AdminProductReviewSummaryResult {
        val review =
            productReviewJpaRepository
                .findById(reviewId)
                .orElseThrow { EntityNotFoundException("리뷰를 찾을 수 없습니다. reviewId=$reviewId") }
        val trimmed = reason?.trim().orEmpty()
        val resolved = trimmed.ifBlank { "관리자 비공개 처리" }
        val before = review.contribution()
        review.hide(LocalDateTime.now(IdolGlowDateTimes.ZONE), resolved)
        val saved = productReviewJpaRepository.save(review)
        val result = toSummaryResponse(saved)
        adminAuditService.log("REVIEW_HIDE", "PRODUCT_REVIEW", saved.id, "reason=${saved.hiddenReason}")
        applyAggregateChange(saved, before)
        return result
    }

    @Transactional
    fun unhideReview(reviewId: Long): AdminProductReviewSummaryResult {
        val review =
            productReviewJpaRepository
                .findById(reviewId)
                .orElseThrow { EntityNotFoundException("리뷰를 찾을 수 없습니다. reviewId=$reviewId") }
        val before = review.contribution()
        review.unhide()
        val saved = productReviewJpaRepository.save(review)
        val result = toSummaryResponse(saved)
        adminAuditService.log("REVIEW_UNHIDE", "PRODUCT_REVIEW", saved.id, null)
        applyAggregateChange(saved, before)
        return result
    }

    private fun applyAggregateChange(
        review: ProductReview,
        before: ReviewContribution,
    ) {
        if (productReviewJpaRepository.isWithdrawnAuthor(review.userId)) {
            productAggregateCounter.recountReviewsOfAuthor(review.userId)
            return
        }
        productAggregateCounter.applyReviewChange(review.product.id, before, review.contribution())
    }

    private fun toSummaryResponse(review: ProductReview): AdminProductReviewSummaryResult {
        val imgs =
            imageRepository
                .findByAggregate(ImageAggregateType.PRODUCT_REVIEW, review.id)
                .map { ProductReviewImageResponse.from(it) }
        return toSummary(review, imgs)
    }

    private fun toSummary(
        review: ProductReview,
        images: List<ProductReviewImageResponse>,
    ): AdminProductReviewSummaryResult {
        val createdAt = review.createdAt ?: LocalDateTime.now()
        return AdminProductReviewSummaryResult(
            reviewId = review.id,
            productId = review.product.id,
            productName = review.product.name,
            userId = review.userId,
            rating = review.rating.value,
            content = review.content,
            createdAt = createdAt,
            hidden = review.isHidden(),
            hiddenReason = review.hiddenReason,
            helpfulCount = review.helpfulCount,
            images = images,
        )
    }

    private fun buildSpec(
        keyword: String?,
        visibility: AdminReviewVisibilityFilter,
    ): Specification<ProductReview> =
        Specification { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            when (visibility) {
                AdminReviewVisibilityFilter.VISIBLE ->
                    predicates.add(cb.isNull(root.get<LocalDateTime>("hiddenAt")))
                AdminReviewVisibilityFilter.HIDDEN ->
                    predicates.add(cb.isNotNull(root.get<LocalDateTime>("hiddenAt")))
                AdminReviewVisibilityFilter.ALL -> Unit
            }

            val trimmed = keyword?.trim().orEmpty()
            if (trimmed.isNotEmpty()) {
                val productJoin = root.join<ProductReview, Product>("product", JoinType.INNER)
                val like = "%${trimmed.lowercase()}%"
                predicates.add(
                    cb.or(
                        cb.like(cb.lower(root.get<String>("content")), like),
                        cb.like(cb.lower(productJoin.get<String>("name")), like),
                    ),
                )
            }

            if (predicates.isEmpty()) {
                cb.conjunction()
            } else {
                cb.and(*predicates.toTypedArray())
            }
        }
}
