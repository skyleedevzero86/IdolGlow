package com.sleekydz86.idolglow.archive.domain

import java.time.LocalDateTime

object ArchivePlaceProductRules {
    const val MAX_LINKS = 5
    val LINKABLE_KINDS: Set<ArchiveGuidePlaceKind> = setOf(ArchiveGuidePlaceKind.FOOD)

    fun linkable(kind: ArchiveGuidePlaceKind): Boolean = kind in LINKABLE_KINDS

    fun validCount(productIds: List<Long>): Boolean =
        productIds.size <= MAX_LINKS && productIds.distinct().size == productIds.size && productIds.all { it > 0 }
}

data class ArchivePlaceProductLink(
    val placeId: Long,
    val productId: Long,
    val displayOrder: Int,
)

data class ArchivePlaceReviewRow(
    val reviewId: Long,
    val productId: Long,
    val rating: Int,
    val content: String,
    val writtenAt: LocalDateTime,
    val verifiedPurchase: Boolean,
)

interface ArchivePlaceProductRepository {
    fun findByPlaceIds(placeIds: Collection<Long>): List<ArchivePlaceProductLink>

    fun replace(
        placeId: Long,
        productIds: List<Long>,
        now: LocalDateTime,
    )

    fun existingProductIds(productIds: Collection<Long>): Set<Long>

    fun bookedCounts(productIds: Collection<Long>): Map<Long, Long>

    fun recentReviews(
        productIds: Collection<Long>,
        size: Int,
    ): List<ArchivePlaceReviewRow>
}
