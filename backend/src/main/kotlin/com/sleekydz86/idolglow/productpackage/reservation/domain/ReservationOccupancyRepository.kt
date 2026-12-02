package com.sleekydz86.idolglow.productpackage.reservation.domain

import java.time.LocalDateTime

interface ReservationOccupancyRepository {
    fun sumOccupiedQuantity(
        slotId: Long,
        now: LocalDateTime,
    ): Int

    fun sumOccupiedQuantityOfUser(
        slotId: Long,
        userId: Long,
        now: LocalDateTime,
    ): Int

    fun findLivePendingIdOfUser(
        slotId: Long,
        userId: Long,
        now: LocalDateTime,
    ): Long?
}
