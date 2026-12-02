package com.sleekydz86.idolglow.productpackage.reservation.infrastructure

import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationOccupancyRepository
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class ReservationOccupancyRepositoryImpl(
    private val occupancyJpaRepository: ReservationOccupancyJpaRepository,
) : ReservationOccupancyRepository {
    override fun sumOccupiedQuantity(
        slotId: Long,
        now: LocalDateTime,
    ): Int = occupancyJpaRepository.sumOccupiedQuantity(slotId, now).toInt()

    override fun sumOccupiedQuantityOfUser(
        slotId: Long,
        userId: Long,
        now: LocalDateTime,
    ): Int = occupancyJpaRepository.sumOccupiedQuantityOfUser(slotId, userId, now).toInt()

    override fun findLivePendingIdOfUser(
        slotId: Long,
        userId: Long,
        now: LocalDateTime,
    ): Long? = occupancyJpaRepository.findLivePendingIdsOfUser(slotId, userId, now).firstOrNull()
}
