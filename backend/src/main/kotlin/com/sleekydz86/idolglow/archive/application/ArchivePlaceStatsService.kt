package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReviewResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceStatResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceStatsResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceFigures
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductLink
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveProductFigure
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventPriceType
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSaleStatus
import com.sleekydz86.idolglow.productpackage.product.domain.eventTotalPrice
import com.sleekydz86.idolglow.productpackage.product.domain.saleStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class ArchivePlaceStatsService(
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val archivePlaceProductRepository: ArchivePlaceProductRepository,
    private val productRepository: ProductRepository,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    fun stats(kind: String?): ArchivePlaceStatsResponse {
        val places = archiveGuidePlaceRepository.findPublishedByKind(ArchiveGuidePlaceKind.parse(kind))
        val links = archivePlaceProductRepository.findByPlaceIds(places.map { it.id })
        val figures = productFigures(links.map { it.productId }.distinct())
        val linksByPlace = links.groupBy { it.placeId }
        val total = ArchivePlaceFigures.of(figures.values)
        return ArchivePlaceStatsResponse(
            rating = total.rating,
            reviewCount = total.reviewCount,
            places = places.map { statOf(it, linksByPlace[it.id].orEmpty(), figures) },
        )
    }

    fun placeStat(placeId: Long): ArchivePlaceStatResponse {
        val place =
            archiveGuidePlaceRepository.findById(placeId)
                ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_NOT_FOUND)
        val links = archivePlaceProductRepository.findByPlaceIds(listOf(place.id))
        return statOf(place, links, productFigures(links.map { it.productId }.distinct()))
    }

    fun reviews(
        kind: String?,
        size: Int?,
    ): List<ArchivePlaceReviewResponse> {
        val limit = size ?: DEFAULT_REVIEW_SIZE
        if (limit !in 1..MAX_REVIEW_SIZE) throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)
        val places = archiveGuidePlaceRepository.findPublishedByKind(ArchiveGuidePlaceKind.parse(kind))
        val codes = places.associate { it.id to it.code }
        val placeOfProduct =
            archivePlaceProductRepository
                .findByPlaceIds(places.map { it.id })
                .groupBy { it.productId }
                .mapValues { (_, links) -> codes.getValue(links.minOf { it.placeId }) }
        return archivePlaceProductRepository.recentReviews(placeOfProduct.keys, limit).map {
            ArchivePlaceReviewResponse(
                reviewId = it.reviewId,
                placeCode = placeOfProduct.getValue(it.productId),
                rating = it.rating,
                content = it.content,
                writtenAt = it.writtenAt,
                verifiedPurchase = it.verifiedPurchase,
            )
        }
    }

    private fun statOf(
        place: ArchiveGuidePlace,
        links: List<ArchivePlaceProductLink>,
        figures: Map<Long, ArchiveProductFigure>,
    ): ArchivePlaceStatResponse {
        val placeFigures = ArchivePlaceFigures.of(links.mapNotNull { figures[it.productId] })
        return ArchivePlaceStatResponse(
            placeId = place.id,
            code = place.code,
            rating = placeFigures.rating,
            reviewCount = placeFigures.reviewCount,
            bookedCount = placeFigures.bookedCount,
            discountPercent = placeFigures.discountPercent,
        )
    }

    private fun productFigures(productIds: List<Long>): Map<Long, ArchiveProductFigure> {
        val booked = archivePlaceProductRepository.bookedCounts(productIds)
        val now = LocalDateTime.now(clock)
        return productRepository.findAllByIds(productIds).associate { product ->
            product.id to
                ArchiveProductFigure(
                    productId = product.id,
                    reviewCount = product.reviewCount,
                    ratingSum = product.ratingSum,
                    bookedCount = booked[product.id] ?: 0,
                    discountPercent = discountOf(product, now),
                )
        }
    }

    private fun discountOf(
        product: Product,
        now: LocalDateTime,
    ): Int? {
        val sale = product.eventSale?.takeIf { product.saleStatus(now) == ProductSaleStatus.ON_SALE }
        val eventPrice = sale?.let { product.eventTotalPrice(now.toLocalDate()) }
        return when {
            sale == null || eventPrice == null -> null
            sale.priceType == ProductEventPriceType.DISCOUNT_RATE -> sale.discountRate
            else -> fixedPriceDiscount(product.totalPrice, eventPrice)
        }
    }

    private fun fixedPriceDiscount(
        regular: BigDecimal,
        eventPrice: BigDecimal,
    ): Int? {
        if (regular.signum() <= 0 || eventPrice >= regular) return null
        return (regular - eventPrice).multiply(PERCENT).divide(regular, 0, RoundingMode.FLOOR).toInt().takeIf { it > 0 }
    }

    private companion object {
        const val DEFAULT_REVIEW_SIZE = 3
        const val MAX_REVIEW_SIZE = 10
        val PERCENT: BigDecimal = BigDecimal(100)
    }
}
