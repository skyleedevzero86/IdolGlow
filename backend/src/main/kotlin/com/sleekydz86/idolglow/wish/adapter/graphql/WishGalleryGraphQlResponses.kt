package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse

data class WishGalleryItemGraphQlResponse(
    val kind: String,
    val wishId: String,
    val wishedAt: String,
    val productId: String,
    val productName: String,
    val thumbnailUrl: String?,
    val minPrice: String,
    val tagNames: List<String>,
    val ended: Boolean,
    val slotId: String?,
    val reservationDate: String?,
    val startTime: String?,
    val endTime: String?,
) {
    companion object {
        fun from(item: WishGalleryItem): WishGalleryItemGraphQlResponse =
            WishGalleryItemGraphQlResponse(
                kind = item.kind.name,
                wishId = item.wishId.asGraphQlId(),
                wishedAt = item.wishedAt.toString(),
                productId = item.productId.asGraphQlId(),
                productName = item.productName,
                thumbnailUrl = item.thumbnailUrl,
                minPrice = item.minPrice.toPlainString(),
                tagNames = item.tagNames,
                ended = item.ended,
                slotId = item.slotId?.asGraphQlId(),
                reservationDate = item.reservationDate?.toString(),
                startTime = item.startTime?.toString(),
                endTime = item.endTime?.toString(),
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
