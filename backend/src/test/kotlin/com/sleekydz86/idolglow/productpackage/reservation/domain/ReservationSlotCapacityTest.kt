package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.time.LocalDateTime

@DisplayName("예약 칸 허용 수")
class ReservationSlotCapacityTest {
    private val expiresAt: LocalDateTime = LocalDateTime.now().plusMinutes(15)

    @DisplayName("C17 새 칸은 허용 1, 잡아 둔 수 0, 확정 수 0 이다")
    @Test
    fun newSlotStartsAsSingle() {
        // given
        val slot = sampleSlot()

        // when
        val remaining = slot.counts.remaining()

        // then
        assertEquals(1, slot.counts.capacity)
        assertEquals(0, slot.counts.heldCount)
        assertEquals(0, slot.counts.bookedCount)
        assertEquals(1, remaining)
    }

    @DisplayName("C17 허용 1 칸은 잡기·확정·취소 때 예전 칸과 수가 함께 바뀐다")
    @Test
    fun singleSlotKeepsCountsInStep() {
        // given
        val slot = sampleSlot()

        // when
        slot.hold(reservationId = 1L, expiresAt = expiresAt)
        val heldAfterHold = slot.counts.heldCount
        slot.confirmBooking(reservationId = 1L)
        val bookedAfterConfirm = slot.counts.bookedCount
        slot.cancelBooking()

        // then
        assertEquals(1, heldAfterHold)
        assertEquals(1, bookedAfterConfirm)
        assertEquals(0, slot.counts.heldCount)
        assertEquals(0, slot.counts.bookedCount)
        assertFalse(slot.isStatusBooked)
    }

    @DisplayName("C17 허용 1 칸의 잡아 둠이 만료되면 다른 예약이 잡을 수 있고 잡아 둔 수는 1 이다")
    @Test
    fun singleSlotExpiredHoldIsReplaced() {
        // given
        val slot = sampleSlot()
        val now = LocalDateTime.now()
        slot.hold(reservationId = 1L, expiresAt = now.plusMinutes(1), now = now)

        // when
        slot.hold(reservationId = 2L, expiresAt = now.plusMinutes(20), now = now.plusMinutes(2))
        slot.releaseHold(reservationId = 1L)

        // then
        assertEquals(2L, slot.holdReservationId)
        assertEquals(1, slot.counts.heldCount)
    }

    @DisplayName("C5 허용 3 칸에 2명·1명을 잡으면 남은 수가 0 이고 1명 더는 거절한다")
    @Test
    fun multiSlotRejectsBeyondCapacity() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2)
        slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 1)

        // when
        val error =
            assertThrows(CustomException::class.java) {
                slot.hold(reservationId = 3L, expiresAt = expiresAt, quantity = 1)
            }

        // then
        assertEquals(ReservationExceptionType.SLOT_HELD, error.getExceptionType())
        assertEquals(0, slot.counts.remaining())
        assertEquals(3, slot.counts.heldCount)
    }

    @DisplayName("C5 남은 수보다 많이 잡으면 거절하고 수는 그대로다")
    @Test
    fun multiSlotRejectsQuantityOverRemaining() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2)

        // when
        assertThrows(CustomException::class.java) {
            slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 2)
        }

        // then
        assertEquals(2, slot.counts.heldCount)
        assertEquals(1, slot.counts.remaining())
    }

    @DisplayName("수 바뀜 표: 잡기 → 확정 → 취소, 잡기 → 풀기 순서로 잡아 둔 수와 확정 수가 바뀐다")
    @Test
    fun multiSlotCountsFollowTransitions() {
        // given
        val slot = sampleSlot().apply { changeCapacity(5) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2)
        slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 3)

        // when
        slot.confirmBooking(reservationId = 1L, quantity = 2)
        slot.releaseHold(reservationId = 2L, quantity = 3)
        val beforeCancel = slot.counts.bookedCount
        slot.cancelBooking(quantity = 2)

        // then
        assertEquals(2, beforeCancel)
        assertEquals(0, slot.counts.heldCount)
        assertEquals(0, slot.counts.bookedCount)
        assertEquals(5, slot.counts.remaining())
    }

    @DisplayName("확정 수가 허용 수에 닿으면 예전 칸 is_booked 도 참이다")
    @Test
    fun multiSlotFullBookingMarksBooked() {
        // given
        val slot = sampleSlot().apply { changeCapacity(2) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2)

        // when
        slot.confirmBooking(reservationId = 1L, quantity = 2)

        // then
        assertTrue(slot.isStatusBooked)
        assertTrue(slot.isUnavailableForWaitlistRegistration())
    }

    @DisplayName("C8 잡아 둔 수보다 많이 풀거나 확정하면 거절한다")
    @Test
    fun multiSlotRejectsNegativeCounts() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 1)

        // when
        val release = assertThrows(IllegalArgumentException::class.java) { slot.releaseHold(1L, quantity = 2) }
        val confirm = assertThrows(IllegalArgumentException::class.java) { slot.confirmBooking(1L, quantity = 2) }

        // then
        assertTrue(release.message!!.contains("잡아 둔 수보다 많이 풀 수 없습니다"))
        assertTrue(confirm.message!!.contains("잡아 둔 수보다 많이 확정할 수 없습니다"))
        assertEquals(1, slot.counts.heldCount)
    }

    @DisplayName("C3 요청 수가 0 이거나 허용 수를 넘으면 거절한다")
    @ParameterizedTest
    @ValueSource(ints = [0, -1, 4])
    fun rejectsQuantityOutOfRange(quantity: Int) {
        // given
        val slot = sampleSlot().apply { changeCapacity(3) }

        // when
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = quantity)
            }

        // then
        assertTrue(error.message!!.contains("요청 수는 1 이상 허용 수 이하여야 합니다"))
        assertEquals(0, slot.counts.heldCount)
    }

    @DisplayName("C1 허용 수는 1 과 10000 을 받고 0 과 10001 은 거절한다")
    @Test
    fun capacityBoundaries() {
        // given
        val slot = sampleSlot()

        // when
        slot.changeCapacity(10_000)
        val atMax = slot.counts.capacity
        slot.changeCapacity(1)
        val atMin = slot.counts.capacity
        val zero = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(0) }
        val over = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(10_001) }

        // then
        assertEquals(10_000, atMax)
        assertEquals(1, atMin)
        assertTrue(zero.message!!.contains("허용 수는 1 이상 10000 이하여야 합니다"))
        assertTrue(over.message!!.contains("허용 수는 1 이상 10000 이하여야 합니다"))
    }

    @DisplayName("C13 허용 수를 잡아 둔 수와 확정 수 합보다 작게 바꾸면 거절한다")
    @Test
    fun capacityCannotGoBelowSold() {
        // given
        val slot = sampleSlot().apply { changeCapacity(5) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2)
        slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 1)
        slot.confirmBooking(reservationId = 2L, quantity = 1)

        // when
        slot.changeCapacity(3)
        val error = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(2) }

        // then
        assertTrue(error.message!!.contains("허용 수를 이미 잡아 둔 수와 확정 수 합보다 작게 바꿀 수 없습니다"))
        assertEquals(3, slot.counts.capacity)
    }

    @DisplayName("결제 대기 중인 예약이 있으면 허용 수를 1 로 바꿀 수 없다")
    @Test
    fun capacityCannotDropToSingleWhileHeld() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3) }
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 1)

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(1) }

        // then
        assertTrue(error.message!!.contains("결제 대기 중인 예약이 있어 허용 수를 1로 바꿀 수 없습니다"))
        assertEquals(3, slot.counts.capacity)
    }

    private fun sampleSlot(): ReservationSlot {
        val visitDate = LocalDate.now().plusDays(3)
        val product =
            Product.createWithTimeSlots(
                name = "테스트 상품",
                description = "설명",
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = visitDate,
                slotEndDate = visitDate,
            )
        return product.reservationSlots.first()
    }
}
