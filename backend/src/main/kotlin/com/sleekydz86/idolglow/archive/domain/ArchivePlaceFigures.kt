package com.sleekydz86.idolglow.archive.domain

import java.math.BigDecimal
import java.math.RoundingMode

data class ArchiveProductFigure(
    val productId: Long,
    val reviewCount: Long,
    val ratingSum: Long,
    val bookedCount: Long,
    val discountPercent: Int?,
)

data class ArchivePlaceFigures(
    val rating: BigDecimal?,
    val reviewCount: Long,
    val bookedCount: Long?,
    val discountPercent: Int?,
) {
    companion object {
        private const val RATING_SCALE = 1

        fun of(products: Collection<ArchiveProductFigure>): ArchivePlaceFigures {
            val distinct = products.distinctBy { it.productId }
            val reviewCount = distinct.sumOf { it.reviewCount }
            val booked = distinct.sumOf { it.bookedCount }
            return ArchivePlaceFigures(
                rating = ratingOf(distinct.sumOf { it.ratingSum }, reviewCount),
                reviewCount = reviewCount,
                bookedCount = booked.takeIf { it > 0 },
                discountPercent = distinct.mapNotNull { it.discountPercent }.maxOrNull(),
            )
        }

        fun ratingOf(
            ratingSum: Long,
            reviewCount: Long,
        ): BigDecimal? {
            if (reviewCount <= 0) return null
            return BigDecimal
                .valueOf(ratingSum)
                .divide(BigDecimal.valueOf(reviewCount), RATING_SCALE, RoundingMode.HALF_UP)
        }
    }
}
