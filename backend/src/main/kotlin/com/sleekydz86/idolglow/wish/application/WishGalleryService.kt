package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryRow
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse
import com.sleekydz86.idolglow.wish.application.dto.WishedProductPagingResponse
import com.sleekydz86.idolglow.wish.domain.WishRepository
import com.sleekydz86.idolglow.wish.domain.isEndedForWish
import com.sleekydz86.idolglow.wish.infrastructure.SlotWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishAvailabilityQueryRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishGalleryJdbcAdapter
import com.sleekydz86.idolglow.wish.infrastructure.WishQueryRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class WishGalleryService(
    private val galleryAdapter: WishGalleryJdbcAdapter,
    private val wishQueryRepository: WishQueryRepository,
    private val availabilityQueryRepository: WishAvailabilityQueryRepository,
    private val availabilityService: WishAvailabilityService,
    private val aggregateImageQueryService: AggregateImageQueryService,
    private val wishRepository: WishRepository,
    private val slotWishRepository: SlotWishJpaRepository,
    private val productRepository: ProductRepository,
) {
    fun page(
        userId: Long,
        page: Int,
        size: Int,
        now: LocalDateTime = LocalDateTime.now(),
    ): OffsetPageResult<WishGalleryItem> {
        val request = OffsetPageRequest.of(page, size)
        val rows = galleryAdapter.findPage(userId, request.page.toLong() * request.size, request.size)
        val productIds = rows.map { it.productId }.distinct()
        val context =
            GalleryContext(
                cards = wishQueryRepository.findProductCards(productIds),
                thumbnails = aggregateImageQueryService.firstProductImageUrlByProductIds(productIds),
                endedProductIds = availabilityService.endedProductIds(productIds, now),
                slots = availabilityQueryRepository.findSlots(rows.mapNotNull { it.slotId }).associateBy { it.id },
                now = now,
            )
        return OffsetPageResult.of(rows.mapNotNull { context.item(it) }, request, galleryAdapter.count(userId))
    }

    fun status(
        userId: Long,
        productId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): WishStatusResponse {
        productRepository.findById(productId)
            ?: throw EntityNotFoundException("ID가 $productId 인 상품을 찾을 수 없습니다.")
        return WishStatusResponse(
            productWished = wishRepository.findByUserIdAndProductId(userId, productId) != null,
            wishedSlotIds = slotWishRepository.findSlotIdsByUserIdAndProductId(userId, productId),
            productEnded = availabilityService.isProductEnded(productId, now),
        )
    }

    private class GalleryContext(
        val cards: Map<Long, WishedProductPagingResponse>,
        val thumbnails: Map<Long, String>,
        val endedProductIds: Set<Long>,
        val slots: Map<Long, ReservationSlot>,
        val now: LocalDateTime,
    ) {
        fun item(row: WishGalleryRow): WishGalleryItem? {
            val card = cards[row.productId] ?: return null
            val slot = row.slotId?.let { slots[it] }
            val productEnded = row.productId in endedProductIds
            return WishGalleryItem(
                kind = row.kind,
                wishId = row.wishId,
                wishedAt = row.wishedAt,
                productId = card.id,
                productName = card.name,
                thumbnailUrl = thumbnails[card.id],
                minPrice = card.minPrice,
                tagNames = card.tagNames.take(MAX_TAGS),
                ended = productEnded || (row.kind == WishKind.SLOT && slot?.isEndedForWish(now) != false),
                slotId = row.slotId,
                reservationDate = slot?.reservationDate,
                startTime = slot?.startTime,
                endTime = slot?.endTime,
            )
        }
    }

    private companion object {
        const val MAX_TAGS = 3
    }
}
