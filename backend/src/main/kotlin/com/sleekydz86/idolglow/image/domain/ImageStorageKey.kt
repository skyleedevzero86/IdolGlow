package com.sleekydz86.idolglow.image.domain

import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import java.util.UUID

object ImageStorageKey {
    const val ROOT = "catalog"

    fun of(
        aggregateType: ImageAggregateType,
        aggregateId: Long,
        extension: String,
    ): String = "$ROOT/${folderOf(aggregateType)}/$aggregateId/${UUID.randomUUID()}$extension"

    private fun folderOf(aggregateType: ImageAggregateType): String =
        when (aggregateType) {
            ImageAggregateType.PRODUCT -> "products"
            ImageAggregateType.OPTION -> "options"
            ImageAggregateType.PRODUCT_REVIEW -> "reviews"
            ImageAggregateType.USER -> "users"
        }
}
