package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime

@Component
class GlowPassBenefitPolicy(
    private val membershipQuery: MembershipQuery,
    @param:Value("\${payment.toss.billing.glow-pass.public-open-days-before:7}")
    private val publicOpenDaysBefore: Long,
    @param:Value("\${payment.toss.billing.glow-pass.early-booking-hours:24}")
    private val earlyBookingHours: Long,
    @param:Value("\${payment.toss.billing.glow-pass.free-cancel-days-member:1}")
    private val freeCancelDaysMember: Long,
    @param:Value("\${payment.toss.billing.glow-pass.free-cancel-days-normal:3}")
    private val freeCancelDaysNormal: Long,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    internal var clock: Clock = Clock.systemDefaultZone()

    fun assertEarlyBookingAllowed(
        userId: Long,
        slot: ReservationSlot,
        now: LocalDateTime = LocalDateTime.now(clock),
    ) {
        val publicOpenAt = publicOpensAt(slot)
        if (!now.isBefore(publicOpenAt)) {
            return
        }
        val memberOpenAt = memberOpensAt(slot)
        val member = membershipQuery.isActive(userId, now)
        if (member && !now.isBefore(memberOpenAt)) {
            return
        }
        if (now.isBefore(memberOpenAt)) {
            throw IllegalArgumentException(
                "아직 예약 오픈 전입니다. memberOpenAt=$memberOpenAt publicOpenAt=$publicOpenAt now=$now",
            )
        }
        throw IllegalArgumentException(
            "일반 예약 오픈 전입니다. Glow Pass 회원은 ${earlyBookingHours}시간 전부터 예약할 수 있습니다. publicOpenAt=$publicOpenAt",
        )
    }

    fun freeCancelDeadline(
        userId: Long,
        reservation: Reservation,
        paidAt: LocalDateTime?,
        now: LocalDateTime = LocalDateTime.now(clock),
    ): LocalDateTime {
        val visitAt = LocalDateTime.of(reservation.visitDate, reservation.visitStartTime)
        val member = membershipQuery.isActive(userId, now)
        val regular = visitAt.minusDays(if (member) freeCancelDaysMember else freeCancelDaysNormal)
        if (paidAt == null || !paidAt.isAfter(regular)) {
            return regular
        }
        return minOf(paidAt.plus(SHORT_NOTICE_CANCEL_WINDOW), visitAt)
    }

    fun assertFreeCancelAllowed(
        userId: Long,
        reservation: Reservation,
        paidAt: LocalDateTime?,
        now: LocalDateTime = LocalDateTime.now(clock),
    ) {
        val deadline = freeCancelDeadline(userId, reservation, paidAt, now)
        if (now.isAfter(deadline)) {
            log.warn("무료 취소 기한이 지난 취소 요청 reservationId={} deadline={} now={}", reservation.id, deadline, now)
            throw CustomException(ReservationExceptionType.FREE_CANCEL_EXPIRED)
        }
    }

    fun isEarlyBooking(reservation: Reservation): Boolean {
        val confirmedAt = reservation.confirmedAt ?: return false
        return confirmedAt.isBefore(publicOpensAt(reservation.reservationSlot))
    }

    fun isFreeOnlyForMember(reservation: Reservation): Boolean {
        val canceledAt = reservation.canceledAt ?: return false
        val visitAt = LocalDateTime.of(reservation.visitDate, reservation.visitStartTime)
        return canceledAt.isAfter(visitAt.minusDays(freeCancelDaysNormal)) &&
            !canceledAt.isAfter(visitAt.minusDays(freeCancelDaysMember))
    }

    fun memberOpenLead(): Duration = Duration.ofDays(publicOpenDaysBefore).plusHours(earlyBookingHours)

    fun publicOpensAt(slot: ReservationSlot): LocalDateTime =
        LocalDateTime.of(slot.reservationDate, slot.startTime).minusDays(publicOpenDaysBefore)

    fun memberOpensAt(slot: ReservationSlot): LocalDateTime = publicOpensAt(slot).minusHours(earlyBookingHours)

    companion object {
        val SHORT_NOTICE_CANCEL_WINDOW: Duration = Duration.ofHours(24)
    }
}
