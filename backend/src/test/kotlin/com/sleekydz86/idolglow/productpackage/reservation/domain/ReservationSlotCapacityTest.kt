package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.CapacityExceptionType
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductKind
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSaleUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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

    @DisplayName("C17 새 칸은 허용 1 이고 남은 수는 1 이다")
    @Test
    fun newSlotStartsAsSingle() {
        // given
        val slot = sampleSlot()

        // when
        val remaining = slot.counts.remaining(occupied = 0)

        // then
        assertEquals(1, slot.counts.capacity)
        assertEquals(1, remaining)
    }

    @DisplayName("C5 허용 3 칸에 차지한 수 2 이면 1명은 잡고 2명은 CAPACITY_EXCEEDED 로 거절한다")
    @Test
    fun multiSlotChecksRoomWithOccupied() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3, occupied = 0) }

        // when
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 1, occupied = 2)
        val error =
            assertThrows(CustomException::class.java) {
                slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 2, occupied = 2)
            }

        // then
        assertEquals(CapacityExceptionType.EXCEEDED, error.getExceptionType())
    }

    @DisplayName("C5 허용 3 칸이 꽉 차면 1명도 거절하고, 허용 수를 넘는 요청도 같은 코드로 거절한다")
    @Test
    fun multiSlotRejectsWhenFullOrTooMany() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3, occupied = 0) }

        // when
        val full =
            assertThrows(CustomException::class.java) {
                slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 1, occupied = 3)
            }
        val tooMany =
            assertThrows(CustomException::class.java) {
                slot.hold(reservationId = 2L, expiresAt = expiresAt, quantity = 4, occupied = 0)
            }

        // then
        assertEquals(CapacityExceptionType.EXCEEDED, full.getExceptionType())
        assertEquals(CapacityExceptionType.EXCEEDED, tooMany.getExceptionType())
    }

    @DisplayName("허용 2 이상 칸은 예전 칸 is_booked·hold_reservation_id 를 쓰지 않는다")
    @Test
    fun multiSlotDoesNotTouchLegacyColumns() {
        // given
        val slot = sampleSlot().apply { changeCapacity(2, occupied = 0) }

        // when
        slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = 2, occupied = 0)
        slot.confirmBooking(reservationId = 1L)

        // then
        assertNull(slot.holdReservationId)
        assertFalse(slot.isStatusBooked)
    }

    @DisplayName("허용 2 이상 칸은 차지한 수가 허용 수에 닿으면 대기 신청 대상이다")
    @Test
    fun multiSlotWaitlistUsesOccupied() {
        // given
        val slot = sampleSlot().apply { changeCapacity(2, occupied = 0) }

        // when
        val full = slot.isUnavailableForWaitlistRegistration(occupied = 2)
        val open = slot.isUnavailableForWaitlistRegistration(occupied = 1)

        // then
        assertTrue(full)
        assertFalse(open)
    }

    @DisplayName("C3 허용 2 이상 칸에서 요청 수가 0 이하이면 거절한다")
    @ParameterizedTest
    @ValueSource(ints = [0, -1])
    fun rejectsNonPositiveQuantity(quantity: Int) {
        // given
        val slot = sampleSlot().apply { changeCapacity(3, occupied = 0) }

        // when
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                slot.hold(reservationId = 1L, expiresAt = expiresAt, quantity = quantity, occupied = 0)
            }

        // then
        assertTrue(error.message!!.contains("요청 수는 1 이상이어야 합니다"))
    }

    @DisplayName("C1 허용 수는 1 과 10000 을 받고 0 과 10001 은 거절한다")
    @Test
    fun capacityBoundaries() {
        // given
        val slot = sampleSlot()

        // when
        slot.changeCapacity(10_000, occupied = 0)
        val atMax = slot.counts.capacity
        slot.changeCapacity(1, occupied = 0)
        val atMin = slot.counts.capacity
        val zero = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(0, occupied = 0) }
        val over = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(10_001, occupied = 0) }

        // then
        assertEquals(10_000, atMax)
        assertEquals(1, atMin)
        assertTrue(zero.message!!.contains("허용 수는 1 이상 10000 이하여야 합니다"))
        assertTrue(over.message!!.contains("허용 수는 1 이상 10000 이하여야 합니다"))
    }

    @DisplayName("C13 허용 수를 차지한 수보다 작게 바꾸면 CAPACITY_BELOW_SOLD 로 거절하고 같으면 받는다")
    @Test
    fun capacityCannotGoBelowOccupied() {
        // given
        val slot = sampleSlot().apply { changeCapacity(5, occupied = 0) }

        // when
        slot.changeCapacity(3, occupied = 3)
        val error = assertThrows(CustomException::class.java) { slot.changeCapacity(2, occupied = 3) }

        // then
        assertEquals(CapacityExceptionType.BELOW_SOLD, error.getExceptionType())
        assertEquals(3, slot.counts.capacity)
    }

    @DisplayName("예약이 있으면 허용 수를 1 로 바꿀 수 없다")
    @Test
    fun capacityCannotDropToSingleWhileOccupied() {
        // given
        val slot = sampleSlot().apply { changeCapacity(3, occupied = 0) }

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { slot.changeCapacity(1, occupied = 1) }

        // then
        assertTrue(error.message!!.contains("허용 수를 1로 바꿀 수 없습니다"))
        assertEquals(3, slot.counts.capacity)
    }

    @DisplayName("C1·C2 상품 허용 수는 1~10000, 1인 최대는 1~허용 수이고 범위 밖은 거절한다")
    @Test
    fun saleUnitBoundaries() {
        // given
        val unit = ProductSaleUnit()

        // when
        unit.change(ProductKind.GOODS, 10_000, 10_000)
        val atMax = unit.perMemberLimit
        unit.change(ProductKind.PLACE, 3, 3)
        val zero = assertThrows(IllegalArgumentException::class.java) { unit.change(ProductKind.PLACE, 3, 0) }
        val aboveSlot = assertThrows(IllegalArgumentException::class.java) { unit.change(ProductKind.PLACE, 3, 4) }
        val slotOver = assertThrows(IllegalArgumentException::class.java) { unit.change(ProductKind.PLACE, 10_001, 1) }

        // then
        assertEquals(10_000, atMax)
        assertEquals(3, unit.perMemberLimit)
        assertEquals(3, unit.slotCapacity)
        assertEquals(ProductKind.PLACE, unit.kind)
        assertTrue(zero.message!!.contains("1인 최대는 1 이상 허용 수 이하여야 합니다"))
        assertTrue(aboveSlot.message!!.contains("1인 최대는 1 이상 허용 수 이하여야 합니다"))
        assertTrue(slotOver.message!!.contains("허용 수는 1 이상 10000 이하여야 합니다"))
    }

    @DisplayName("C12 새 칸은 넘겨받은 허용 수로 만들어지고, 넘기지 않으면 1 이다")
    @Test
    fun newSlotUsesGivenCapacity() {
        // given
        val product = sampleSlot().product

        // when
        val given = newSlot(product, initialCapacity = 7)
        val plain = newSlot(product, initialCapacity = null)

        // then
        assertEquals(7, given.counts.capacity)
        assertEquals(1, plain.counts.capacity)
    }

    private fun newSlot(
        product: Product,
        initialCapacity: Int?,
    ): ReservationSlot {
        val date = LocalDate.now().plusDays(5)
        val start = java.time.LocalTime.of(10, 0)
        val end = java.time.LocalTime.of(11, 0)
        return if (initialCapacity == null) {
            ReservationSlot(product = product, reservationDate = date, startTime = start, endTime = end)
        } else {
            ReservationSlot(
                product = product,
                reservationDate = date,
                startTime = start,
                endTime = end,
                initialCapacity = initialCapacity,
            )
        }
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
