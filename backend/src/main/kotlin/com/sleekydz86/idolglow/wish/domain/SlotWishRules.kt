package com.sleekydz86.idolglow.wish.domain

import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import java.time.LocalDateTime

fun ReservationSlot.startsAt(): LocalDateTime = LocalDateTime.of(reservationDate, startTime)

fun ReservationSlot.isEndedForWish(now: LocalDateTime): Boolean = isStatusBooked || !startsAt().isAfter(now)
