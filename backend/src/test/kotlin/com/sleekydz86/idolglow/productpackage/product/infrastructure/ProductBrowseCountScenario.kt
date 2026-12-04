package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventPriceType
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSort
import com.sleekydz86.idolglow.productpackage.product.domain.dto.ProductSearchCriteria
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class ProductBrowseCountScenario(
    private val productJpaRepository: ProductJpaRepository,
    private val today: LocalDate,
) {
    val keyword: String = "browsecnt${UUID.randomUUID().toString().take(8)}"
    val tag: String = "tag${UUID.randomUUID().toString().take(8)}"

    fun seed(): Map<String, Long> {
        val other = Product(name = "other${UUID.randomUUID().toString().take(8)}", description = "다른 키워드")
        other.addTags(listOf(tag))
        other.changeEventSale(today, today, ProductEventPriceType.DISCOUNT_RATE, DISCOUNT_RATE, null)
        productJpaRepository.saveAndFlush(other)
        return PRODUCT_SPECS.associate { spec ->
            val product = Product(name = "$keyword ${spec.label}", description = "총 건수 시험")
            if (spec.tagged) product.addTags(listOf(tag))
            spec.event?.let { (start, end) ->
                product.changeEventSale(
                    today.plusDays(start),
                    today.plusDays(end),
                    ProductEventPriceType.DISCOUNT_RATE,
                    DISCOUNT_RATE,
                    null,
                )
            }
            spec.label to productJpaRepository.saveAndFlush(product).id
        }
    }

    fun criteria(
        sort: ProductSort = ProductSort.POPULARITY,
        eventOnly: Boolean = false,
        tagged: Boolean = false,
        size: Int = 20,
        offset: Int = 0,
        lastId: Long? = null,
        keyword: String = this.keyword,
    ): ProductSearchCriteria =
        ProductSearchCriteria(
            lastId = lastId,
            offset = offset,
            size = size,
            tag = if (tagged) tag else null,
            tags = emptyList(),
            keyword = keyword,
            minPrice = null,
            maxPrice = null,
            visitDate = null,
            reservableOnly = false,
            sort = sort,
            nearLatitude = null,
            nearLongitude = null,
            radiusMeters = null,
            now = LocalDateTime.now(),
            today = today,
            eventOnly = eventOnly,
        )

    private data class Spec(
        val label: String,
        val tagged: Boolean,
        val event: Pair<Long, Long>?,
    )

    companion object {
        private const val DISCOUNT_RATE = 30
        const val TOTAL = 5
        const val TAGGED = 3
        val ACTIVE_LABELS: Set<String> = setOf("startsToday", "endsToday")

        private val PRODUCT_SPECS =
            listOf(
                Spec("startsTomorrow", tagged = false, event = 1L to 5L),
                Spec("startsToday", tagged = true, event = 0L to 3L),
                Spec("endsToday", tagged = false, event = -3L to 0L),
                Spec("endedYesterday", tagged = true, event = -5L to -1L),
                Spec("noEvent", tagged = true, event = null),
            )
    }
}
