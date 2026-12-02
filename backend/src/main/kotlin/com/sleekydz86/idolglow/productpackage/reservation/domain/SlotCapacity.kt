package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import org.hibernate.annotations.ColumnDefault

@Embeddable
class SlotCapacity {
    @Column(name = "capacity", nullable = false)
    @ColumnDefault("1")
    var capacity: Int = 1
        private set

    @Column(name = "held_count", nullable = false)
    @ColumnDefault("0")
    var heldCount: Int = 0
        private set

    @Column(name = "booked_count", nullable = false)
    @ColumnDefault("0")
    var bookedCount: Int = 0
        private set

    fun remaining(): Int = capacity - heldCount - bookedCount

    fun isSingle(): Boolean = capacity == 1

    fun isFull(): Boolean = bookedCount >= capacity

    fun requireQuantity(quantity: Int) {
        require(quantity in 1..capacity) { "요청 수는 1 이상 허용 수 이하여야 합니다. quantity=$quantity capacity=$capacity" }
    }

    fun hold(quantity: Int) {
        if (remaining() < quantity) throw CustomException(ReservationExceptionType.SLOT_HELD)
        heldCount += quantity
    }

    fun confirm(quantity: Int) {
        require(heldCount >= quantity) { "잡아 둔 수보다 많이 확정할 수 없습니다. quantity=$quantity held=$heldCount" }
        heldCount -= quantity
        bookedCount += quantity
    }

    fun release(quantity: Int) {
        require(heldCount >= quantity) { "잡아 둔 수보다 많이 풀 수 없습니다. quantity=$quantity held=$heldCount" }
        heldCount -= quantity
    }

    fun cancel(quantity: Int) {
        require(bookedCount >= quantity) { "확정 수보다 많이 취소할 수 없습니다. quantity=$quantity booked=$bookedCount" }
        bookedCount -= quantity
    }

    fun change(newCapacity: Int) {
        require(newCapacity in 1..MAX_CAPACITY) { "허용 수는 1 이상 $MAX_CAPACITY 이하여야 합니다. capacity=$newCapacity" }
        require(newCapacity >= heldCount + bookedCount) {
            "허용 수를 이미 잡아 둔 수와 확정 수 합보다 작게 바꿀 수 없습니다. capacity=$newCapacity"
        }
        require(newCapacity > 1 || heldCount == 0) { "결제 대기 중인 예약이 있어 허용 수를 1로 바꿀 수 없습니다." }
        capacity = newCapacity
    }

    fun setSingle(
        held: Int,
        booked: Int,
    ) {
        check(isSingle()) { "허용 1 칸에서만 수를 바로 맞출 수 있습니다. capacity=$capacity" }
        heldCount = held
        bookedCount = booked
    }

    companion object {
        const val MAX_CAPACITY: Int = 10_000
    }
}
