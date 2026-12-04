package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import com.sleekydz86.idolglow.wish.domain.SlotWish
import com.sleekydz86.idolglow.wish.domain.Wish
import com.sleekydz86.idolglow.wish.domain.WishRepository
import com.sleekydz86.idolglow.wish.domain.isEndedForWish
import com.sleekydz86.idolglow.wish.infrastructure.SlotWishJpaRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional
@Service
class WishCommandService(
    private val userRepository: UserRepository,
    private val productRepository: ProductRepository,
    private val wishRepository: WishRepository,
    private val productAggregateCounter: ProductAggregateCounter,
    private val slotRepository: ReservationSlotRepository,
    private val slotWishRepository: SlotWishJpaRepository,
    private val availabilityService: WishAvailabilityService,
) {
    fun toggle(
        userId: Long,
        productId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): WishToggleResponse {
        val user = loadUser(userId)
        val product = loadProduct(productId)
        val existing = wishRepository.findByUserIdAndProductId(userId, productId)
        if (existing != null) {
            productAggregateCounter.changeWishCount(productId, -1L)
            wishRepository.delete(existing)
            return WishToggleResponse(existing.id, false)
        }
        if (availabilityService.isProductEnded(productId, now)) {
            throw CustomException(WishExceptionType.PRODUCT_ENDED)
        }
        productAggregateCounter.changeWishCount(productId, 1L)
        val saved = wishRepository.save(Wish(user = user, product = product))
        return WishToggleResponse(saved.id, true)
    }

    fun toggleSlot(
        userId: Long,
        slotId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): WishToggleResponse {
        loadUser(userId)
        val slot = loadSlot(slotId)
        val existing = slotWishRepository.findByUserIdAndReservationSlotId(userId, slotId)
        if (existing != null) {
            slotWishRepository.delete(existing)
            return WishToggleResponse(existing.id, false)
        }
        if (slot.isEndedForWish(now) || availabilityService.isProductEnded(slot.product.id, now)) {
            throw CustomException(WishExceptionType.SLOT_ENDED)
        }
        val saved = slotWishRepository.saveAndFlush(SlotWish(userId = userId, reservationSlot = slot))
        return WishToggleResponse(saved.id, true)
    }

    private fun loadUser(userId: Long): User =
        userRepository.findById(userId)
            ?: throw EntityNotFoundException("ID가 $userId 인 사용자를 찾을 수 없습니다.")

    private fun loadProduct(productId: Long): Product =
        productRepository.findById(productId)
            ?: throw EntityNotFoundException("ID가 $productId 인 상품을 찾을 수 없습니다.")

    private fun loadSlot(slotId: Long): ReservationSlot =
        slotRepository.findById(slotId)
            ?: throw EntityNotFoundException("ID가 $slotId 인 예약 시간을 찾을 수 없습니다.")
}
