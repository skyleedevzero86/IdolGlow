package com.sleekydz86.idolglow.productpackage.product.domain

import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import java.time.LocalDate
import java.time.LocalTime

data class ReservationSlotRange(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
) {
    init {
        require(!endDate.isBefore(startDate)) { "종료일은 시작일보다 빠를 수 없습니다." }
        require(startTime < endTime) { "예약 시작 시간은 종료 시간보다 빨라야 합니다." }
    }

    fun contains(slot: ReservationSlot): Boolean =
        !slot.reservationDate.isBefore(startDate) &&
            !slot.reservationDate.isAfter(endDate) &&
            slot.startTime >= startTime &&
            slot.endTime <= endTime

    fun slotStarts(): List<Pair<LocalDate, LocalTime>> =
        generateSequence(startDate) { it.plusDays(1) }
            .takeWhile { !it.isAfter(endDate) }
            .flatMap { date -> startTimesOfDay().map { date to it } }
            .toList()

    fun slotEndOf(slotStart: LocalTime): LocalTime = minOf(slotStart.plusHours(1), endTime)

    private fun startTimesOfDay(): Sequence<LocalTime> =
        generateSequence(startTime) { current -> current.plusHours(1).takeIf { it > current } }
            .takeWhile { it < endTime }

    companion object {
        fun covering(slots: Collection<ReservationSlot>): ReservationSlotRange? =
            if (slots.isEmpty()) {
                null
            } else {
                ReservationSlotRange(
                    startDate = slots.minOf { it.reservationDate },
                    endDate = slots.maxOf { it.reservationDate },
                    startTime = slots.minOf { it.startTime },
                    endTime = slots.maxOf { it.endTime },
                )
            }
    }
}
