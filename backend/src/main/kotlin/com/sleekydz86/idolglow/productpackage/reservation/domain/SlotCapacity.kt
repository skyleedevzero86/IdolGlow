package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.CapacityExceptionType
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import org.hibernate.annotations.ColumnDefault

@Embeddable
class SlotCapacity {
    @Column(name = "capacity", nullable = false)
    @ColumnDefault("1")
    var capacity: Int = 1
        private set

    fun isSingle(): Boolean = capacity == 1

    fun remaining(occupied: Int): Int = (capacity - occupied).coerceAtLeast(0)

    fun requireQuantity(quantity: Int) {
        require(quantity in 1..capacity) { "요청 수는 1 이상 허용 수 이하여야 합니다. quantity=$quantity capacity=$capacity" }
    }

    fun requireRoom(
        occupied: Int,
        quantity: Int,
    ) {
        if (occupied + quantity > capacity) throw CustomException(CapacityExceptionType.EXCEEDED)
    }

    fun change(
        newCapacity: Int,
        occupied: Int,
    ) {
        require(newCapacity in 1..MAX_CAPACITY) { "허용 수는 1 이상 $MAX_CAPACITY 이하여야 합니다. capacity=$newCapacity" }
        if (newCapacity < occupied) throw CustomException(CapacityExceptionType.BELOW_SOLD)
        require(newCapacity > 1 || occupied == 0) { "결제 대기나 확정 예약이 있어 허용 수를 1로 바꿀 수 없습니다." }
        capacity = newCapacity
    }

    companion object {
        const val MAX_CAPACITY: Int = 10_000
    }
}
