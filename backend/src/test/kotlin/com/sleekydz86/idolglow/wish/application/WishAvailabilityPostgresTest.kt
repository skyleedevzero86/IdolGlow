package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventPriceType
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

@DisplayName("찜 끝남 계산 PostgreSQL")
class WishAvailabilityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var service: WishAvailabilityService

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    private val today: LocalDate = LocalDate.now()
    private val now: LocalDateTime = LocalDateTime.of(today, LocalTime.NOON)

    @DisplayName("R5 이벤트 종료일 당일은 판매 중이고 다음 날부터 끝난 상품이다")
    @Test
    fun eventEndBoundary() {
        // given
        val lastDay = product(today.plusDays(2), today.plusDays(2)).also { withEvent(it, today) }
        val ended = product(today.plusDays(2), today.plusDays(2)).also { withEvent(it, today.minusDays(1)) }

        // when
        val result = service.endedProductIds(listOf(lastDay.id, ended.id), now)

        // then
        assertEquals(setOf(ended.id), result)
    }

    @DisplayName("R5 남은 칸이 없으면 끝난 상품이고, 오늘 지금 이후 칸이 하나라도 있으면 판매 중이다")
    @Test
    fun openSlotDecidesEnded() {
        // given
        val pastOnly = product(today.minusDays(1), today.minusDays(1))
        val todayAfterNoon = product(today, today)
        val upToNoon = product(today, today, endTime = LocalTime.of(13, 0))
        val future = product(today.plusDays(1), today.plusDays(1))

        // when
        val result = service.endedProductIds(listOf(pastOnly.id, todayAfterNoon.id, upToNoon.id, future.id), now)

        // then
        assertEquals(setOf(pastOnly.id, upToNoon.id), result)
    }

    @DisplayName("R3·R5 남은 칸이 모두 예약되면 끝난 상품이다")
    @Test
    fun allBookedIsEnded() {
        // given
        val booked = product(today.plusDays(1), today.plusDays(1), endTime = LocalTime.of(10, 0))
        val slot = slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(booked.id).single()
        slot.hold(reservationId = 91L, expiresAt = now.plusMinutes(10), now = now)
        slot.confirmBooking(reservationId = 91L, now = now)
        slotRepository.saveAndFlush(slot)

        // when
        val result = service.endedProductIds(listOf(booked.id), now)

        // then
        assertEquals(setOf(booked.id), result)
    }

    @DisplayName("R4 결제 중 선점된 칸만 남은 상품은 끝나지 않은 상품이다")
    @Test
    fun heldOnlyIsOpen() {
        // given
        val held = product(today.plusDays(1), today.plusDays(1), endTime = LocalTime.of(10, 0))
        val slot = slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(held.id).single()
        slot.hold(reservationId = 92L, expiresAt = now.plusMinutes(10), now = now)
        slotRepository.saveAndFlush(slot)

        // when
        val result = service.endedProductIds(listOf(held.id), now)

        // then
        assertEquals(emptySet<Long>(), result)
    }

    private fun product(
        startDate: LocalDate,
        endDate: LocalDate,
        endTime: LocalTime = LocalTime.of(16, 0),
    ): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "찜${UUID.randomUUID().toString().take(8)}",
                description = "설명",
                basePrice = BigDecimal("10000"),
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = startDate,
                slotEndDate = endDate,
                slotEndTime = endTime,
            ),
        )

    private fun withEvent(
        product: Product,
        endsOn: LocalDate,
    ) {
        product.changeEventSale(endsOn.minusDays(5), endsOn, ProductEventPriceType.DISCOUNT_RATE, 10, null)
        productCommandRepository.save(product)
    }
}
