package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.wish.application.dto.WishStatusesResponse
import com.sleekydz86.idolglow.wish.infrastructure.EventInfoWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.LuckyDrawWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class WishStatusService(
    private val wishJpaRepository: WishJpaRepository,
    private val eventInfoWishRepository: EventInfoWishJpaRepository,
    private val luckyDrawWishRepository: LuckyDrawWishJpaRepository,
    private val luckyDrawRepository: LuckyDrawJpaRepository,
    private val availabilityService: WishAvailabilityService,
) {
    fun statuses(
        userId: Long,
        productIds: Collection<Long>,
        eventKeys: Collection<String>,
        luckyDrawIds: Collection<Long>,
        now: LocalDateTime = LocalDateTime.now(IdolGlowDateTimes.ZONE),
    ): WishStatusesResponse {
        val products = productIds.distinct()
        val events = eventKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val draws = luckyDrawIds.distinct()
        if (listOf(products.size, events.size, draws.size).any { it > MAX_PER_KIND }) {
            throw CustomException(WishExceptionType.STATUS_TOO_MANY)
        }
        return WishStatusesResponse(
            wishedProductIds = products.ifNotEmpty { wishJpaRepository.findWishedProductIds(userId, it) },
            endedProductIds = availabilityService.endedProductIds(products, now).sorted(),
            wishedEventKeys = events.ifNotEmpty { eventInfoWishRepository.findWishedEventKeys(userId, it) },
            wishedLuckyDrawIds = draws.ifNotEmpty { luckyDrawWishRepository.findWishedDrawIds(userId, it) },
            endedLuckyDrawIds =
                draws.ifNotEmpty { ids ->
                    luckyDrawRepository.findAllById(ids).filter { it.isEntryEnded(now) }.map { it.id }
                },
        )
    }

    private fun <T, R : Comparable<R>> List<T>.ifNotEmpty(query: (List<T>) -> List<R>): List<R> =
        if (isEmpty()) emptyList() else query(this).sorted()

    private companion object {
        const val MAX_PER_KIND = 50
    }
}
