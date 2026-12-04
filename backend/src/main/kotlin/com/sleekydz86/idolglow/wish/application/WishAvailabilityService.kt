package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventStatus
import com.sleekydz86.idolglow.productpackage.product.domain.eventStatus
import com.sleekydz86.idolglow.wish.infrastructure.WishAvailabilityQueryRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class WishAvailabilityService(
    private val queryRepository: WishAvailabilityQueryRepository,
) {
    fun endedProductIds(
        productIds: Collection<Long>,
        now: LocalDateTime,
    ): Set<Long> {
        if (productIds.isEmpty()) {
            return emptySet()
        }
        val today = now.toLocalDate()
        val eventEnded =
            queryRepository
                .findProducts(productIds)
                .filter { it.eventStatus(today) == ProductEventStatus.ENDED }
                .map { it.id }
        val withOpenSlot = queryRepository.findProductIdsWithOpenSlot(productIds, now)
        return productIds.filterNot { it in withOpenSlot }.toSet() + eventEnded
    }

    fun isProductEnded(
        productId: Long,
        now: LocalDateTime,
    ): Boolean = productId in endedProductIds(listOf(productId), now)
}
