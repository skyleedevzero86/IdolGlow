package com.sleekydz86.idolglow.wish.domain

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@DisplayName("시간 칸 찜 끝남 규칙")
class SlotWishRulesTest {
    private val date = LocalDate.of(2026, 12, 5)
    private val start = LocalTime.of(10, 0)
    private val startAt = LocalDateTime.of(date, start)

    @DisplayName("R3 시작 시각과 지금이 같으면 끝난 칸이다")
    @Test
    fun startEqualsNowIsEnded() {
        // given
        val slot = slot()

        // when
        val ended = slot.isEndedForWish(startAt)

        // then
        assertTrue(ended)
    }

    @DisplayName("R3 시작 1초 전이면 끝나지 않은 칸이다")
    @Test
    fun oneSecondBeforeStartIsOpen() {
        // given
        val slot = slot()

        // when
        val ended = slot.isEndedForWish(startAt.minusSeconds(1))

        // then
        assertFalse(ended)
    }

    @DisplayName("R3 예약된 칸은 시작 전이어도 끝난 칸이다")
    @Test
    fun bookedIsEnded() {
        // given
        val now = startAt.minusDays(1)
        val slot =
            slot().also {
                it.hold(reservationId = 7L, expiresAt = now.plusMinutes(10), now = now)
                it.confirmBooking(reservationId = 7L, now = now)
            }

        // when
        val ended = slot.isEndedForWish(now)

        // then
        assertTrue(ended)
    }

    @DisplayName("R4 결제 중 선점된 칸은 끝난 칸으로 보지 않는다")
    @Test
    fun heldIsNotEnded() {
        // given
        val now = startAt.minusDays(1)
        val slot = slot().also { it.hold(reservationId = 7L, expiresAt = now.plusMinutes(10), now = now) }

        // when
        val ended = slot.isEndedForWish(now)

        // then
        assertFalse(ended)
    }

    private fun slot(): ReservationSlot {
        val product = mockk<Product>(relaxed = true)
        every { product.id } returns 1L
        return ReservationSlot(
            product = product,
            reservationDate = date,
            startTime = start,
            endTime = start.plusHours(1),
        )
    }
}
