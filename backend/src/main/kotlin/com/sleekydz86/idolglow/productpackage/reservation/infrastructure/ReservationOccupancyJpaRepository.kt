package com.sleekydz86.idolglow.productpackage.reservation.infrastructure

import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface ReservationOccupancyJpaRepository : Repository<Reservation, Long> {
    @Query(
        "select coalesce(sum(r.quantity), 0) from Reservation r where r.reservationSlot.id = :slotId " +
            "and (r.status = :booked or (r.status = :pending and r.expiresAt > :now))",
    )
    fun sumOccupiedQuantity(
        @Param("slotId") slotId: Long,
        @Param("now") now: LocalDateTime,
        @Param("booked") booked: ReservationStatus = ReservationStatus.BOOKED,
        @Param("pending") pending: ReservationStatus = ReservationStatus.PENDING,
    ): Long

    @Query(
        "select coalesce(sum(r.quantity), 0) from Reservation r where r.reservationSlot.id = :slotId " +
            "and r.userId = :userId and (r.status = :booked or (r.status = :pending and r.expiresAt > :now))",
    )
    fun sumOccupiedQuantityOfUser(
        @Param("slotId") slotId: Long,
        @Param("userId") userId: Long,
        @Param("now") now: LocalDateTime,
        @Param("booked") booked: ReservationStatus = ReservationStatus.BOOKED,
        @Param("pending") pending: ReservationStatus = ReservationStatus.PENDING,
    ): Long

    @Query(
        "select r.id from Reservation r where r.reservationSlot.id = :slotId and r.userId = :userId " +
            "and r.status = :pending and r.expiresAt > :now order by r.id",
    )
    fun findLivePendingIdsOfUser(
        @Param("slotId") slotId: Long,
        @Param("userId") userId: Long,
        @Param("now") now: LocalDateTime,
        @Param("pending") pending: ReservationStatus = ReservationStatus.PENDING,
    ): List<Long>
}
