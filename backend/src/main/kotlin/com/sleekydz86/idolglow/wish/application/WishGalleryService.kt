package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryRow
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse
import com.sleekydz86.idolglow.wish.application.dto.WishedProductPagingResponse
import com.sleekydz86.idolglow.wish.domain.EventInfoWish
import com.sleekydz86.idolglow.wish.domain.WishRepository
import com.sleekydz86.idolglow.wish.domain.isEndedForWish
import com.sleekydz86.idolglow.wish.infrastructure.EventInfoWishJpaRepository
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
    private val eventInfoWishRepository: EventInfoWishJpaRepository,
    private val luckyDrawRepository: LuckyDrawJpaRepository,
) {
    fun page(
        userId: Long,
        page: Int,
        size: Int,
        now: LocalDateTime = LocalDateTime.now(IdolGlowDateTimes.ZONE),
    ): OffsetPageResult<WishGalleryItem> {
        val request = OffsetPageRequest.of(page, size)
        val rows = galleryAdapter.findPage(userId, request.page.toLong() * request.size, request.size)
        val productIds = rows.mapNotNull { it.productId }.distinct()
        val eventWishIds = rows.filter { it.kind == WishKind.EVENT_INFO }.map { it.wishId }
        val context =
            GalleryContext(
                cards = wishQueryRepository.findProductCards(productIds),
                thumbnails = aggregateImageQueryService.firstProductImageUrlByProductIds(productIds),
                endedProductIds = availabilityService.endedProductIds(productIds, now),
                slots = availabilityQueryRepository.findSlots(rows.mapNotNull { it.slotId }).associateBy { it.id },
                eventWishes = eventInfoWishRepository.findAllByIdIn(eventWishIds).associateBy { it.id },
                luckyDraws = luckyDrawRepository.findAllById(rows.mapNotNull { it.luckyDrawId }).associateBy { it.id },
                now = now,
            )
        return OffsetPageResult.of(rows.mapNotNull { context.item(it) }, request, galleryAdapter.count(userId))
    }

    fun status(
        userId: Long,
        productId: Long,
        now: LocalDateTime = LocalDateTime.now(IdolGlowDateTimes.ZONE),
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
        val eventWishes: Map<Long, EventInfoWish>,
        val luckyDraws: Map<Long, LuckyDraw>,
        val now: LocalDateTime,
    ) {
        fun item(row: WishGalleryRow): WishGalleryItem? =
            when (row.kind) {
                WishKind.EVENT_INFO -> eventItem(row)
                WishKind.LUCKY_DRAW -> luckyDrawItem(row)
                WishKind.PRODUCT, WishKind.SLOT -> productItem(row)
            }

        private fun eventItem(row: WishGalleryRow): WishGalleryItem? {
            val wish = eventWishes[row.wishId] ?: return null
            return emptyItem(row).copy(
                thumbnailUrl = wish.imageUrl,
                ended = wish.isEnded(now.toLocalDate()),
                eventKey = wish.eventKey,
                title = wish.title,
                startDate = wish.startsOn,
                endDate = wish.endsOn,
            )
        }

        private fun luckyDrawItem(row: WishGalleryRow): WishGalleryItem? {
            val draw = row.luckyDrawId?.let { luckyDraws[it] } ?: return null
            return emptyItem(row).copy(
                ended = draw.isEntryEnded(now),
                title = draw.title,
                luckyDrawId = draw.id,
                prizeName = draw.prizeName,
                entryEndsAt = draw.entryEndsAt,
            )
        }

        private fun emptyItem(row: WishGalleryRow): WishGalleryItem =
            WishGalleryItem(
                kind = row.kind,
                wishId = row.wishId,
                wishedAt = row.wishedAt,
                productId = null,
                productName = null,
                thumbnailUrl = null,
                minPrice = null,
                tagNames = emptyList(),
                ended = false,
                slotId = null,
                reservationDate = null,
                startTime = null,
                endTime = null,
            )

        private fun productItem(row: WishGalleryRow): WishGalleryItem? {
            val card = row.productId?.let { cards[it] } ?: return null
            val slot = row.slotId?.let { slots[it] }
            val productEnded = card.id in endedProductIds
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
