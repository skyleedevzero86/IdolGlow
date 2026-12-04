package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse
import com.sleekydz86.idolglow.wish.application.dto.WishStatusesResponse

data class WishGalleryItemGraphQlResponse(
    val kind: String,
    val wishId: String,
    val wishedAt: String,
    val productId: String?,
    val productName: String?,
    val thumbnailUrl: String?,
    val minPrice: String?,
    val tagNames: List<String>,
    val ended: Boolean,
    val slotId: String?,
    val reservationDate: String?,
    val startTime: String?,
    val endTime: String?,
    val eventKey: String?,
    val title: String?,
    val startDate: String?,
    val endDate: String?,
    val luckyDrawId: String?,
    val prizeName: String?,
    val entryEndsAt: String?,
) {
    companion object {
        fun from(item: WishGalleryItem): WishGalleryItemGraphQlResponse =
            WishGalleryItemGraphQlResponse(
                kind = item.kind.name,
                wishId = item.wishId.asGraphQlId(),
                wishedAt = item.wishedAt.toString(),
                productId = item.productId?.asGraphQlId(),
                productName = item.productName,
                thumbnailUrl = item.thumbnailUrl,
                minPrice = item.minPrice?.toPlainString(),
                tagNames = item.tagNames,
                ended = item.ended,
                slotId = item.slotId?.asGraphQlId(),
                reservationDate = item.reservationDate?.toString(),
                startTime = item.startTime?.toString(),
                endTime = item.endTime?.toString(),
                eventKey = item.eventKey,
                title = item.title,
                startDate = item.startDate?.toString(),
                endDate = item.endDate?.toString(),
                luckyDrawId = item.luckyDrawId?.asGraphQlId(),
                prizeName = item.prizeName,
                entryEndsAt = item.entryEndsAt?.toString(),
            )
    }
}

data class WishGalleryPageGraphQlResponse(
    val items: List<WishGalleryItemGraphQlResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Int,
    val totalPages: Int,
) {
    companion object {
        fun from(result: OffsetPageResult<WishGalleryItem>): WishGalleryPageGraphQlResponse =
            WishGalleryPageGraphQlResponse(
                items = result.items.map(WishGalleryItemGraphQlResponse::from),
                page = result.page,
                size = result.size,
                totalElements = result.totalElements.toInt(),
                totalPages = result.totalPages,
            )
    }
}

data class WishStatusGraphQlResponse(
    val productWished: Boolean,
    val wishedSlotIds: List<String>,
    val productEnded: Boolean,
) {
    companion object {
        fun from(response: WishStatusResponse): WishStatusGraphQlResponse =
            WishStatusGraphQlResponse(
                productWished = response.productWished,
                wishedSlotIds = response.wishedSlotIds.map { it.asGraphQlId() },
                productEnded = response.productEnded,
            )
    }
}

data class WishStatusesGraphQlResponse(
    val wishedProductIds: List<String>,
    val endedProductIds: List<String>,
    val wishedEventKeys: List<String>,
    val wishedLuckyDrawIds: List<String>,
    val endedLuckyDrawIds: List<String>,
) {
    companion object {
        fun from(response: WishStatusesResponse): WishStatusesGraphQlResponse =
            WishStatusesGraphQlResponse(
                wishedProductIds = response.wishedProductIds.map { it.asGraphQlId() },
                endedProductIds = response.endedProductIds.map { it.asGraphQlId() },
                wishedEventKeys = response.wishedEventKeys,
                wishedLuckyDrawIds = response.wishedLuckyDrawIds.map { it.asGraphQlId() },
                endedLuckyDrawIds = response.endedLuckyDrawIds.map { it.asGraphQlId() },
            )
    }
}
