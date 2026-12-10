package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.payment.application.GlowPassBenefitPolicy
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.OpenReservationSlotResponse
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationOccupancyRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional(readOnly = true)
@Service
class ReservationSlotQueryService(
    private val reservationSlotRepository: ReservationSlotRepository,
    private val reservationRepository: ReservationRepository,
    private val reservationCommandService: ReservationCommandService,
    private val benefitPolicy: GlowPassBenefitPolicy,
    private val occupancyRepository: ReservationOccupancyRepository,
) {
    fun upcomingSlots(
        productId: Long,
        userId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): List<OpenReservationSlotResponse> {
        val price = reservationCommandService.expectedSlotPrice(productId, userId, now)
        val myPendingIds = reservationRepository.findPendingIdsByUserIdAndProductId(userId, productId).toSet()
        return reservationSlotRepository
            .findAllByProductId(productId)
            .filter { LocalDateTime.of(it.reservationDate, it.startTime).isAfter(now) }
            .take(MAX_SLOTS)
            .map { slot ->
                val heldByMe = isHeldBy(slot, userId, myPendingIds, now)
                OpenReservationSlotResponse(
                    reservationSlotId = slot.id,
                    reservationDate = slot.reservationDate,
                    startTime = slot.startTime,
                    endTime = slot.endTime,
                    available = heldByMe || !slot.isUnavailableForWaitlistRegistration(now, occupiedOf(slot, now)),
                    heldByMe = heldByMe,
                    memberOpenAt = benefitPolicy.memberOpensAt(slot),
                    publicOpenAt = benefitPolicy.publicOpensAt(slot),
                    totalPrice = price.totalPrice,
                    memberPrice = price.memberPrice,
                    membershipApplied = price.membershipApplied,
                )
            }
    }

    private fun isHeldBy(
        slot: ReservationSlot,
        userId: Long,
        myPendingIds: Set<Long>,
        now: LocalDateTime,
    ): Boolean {
        if (!slot.counts.isSingle()) {
            return occupancyRepository.findLivePendingIdOfUser(slot.id, userId, now) != null
        }
        return slot.holdReservationId in myPendingIds && slot.holdExpiresAt?.isAfter(now) == true
    }

    private fun occupiedOf(
        slot: ReservationSlot,
        now: LocalDateTime,
    ): Int = if (slot.counts.isSingle()) 0 else occupancyRepository.sumOccupiedQuantity(slot.id, now)

    private companion object {
        const val MAX_SLOTS = 30
    }
}
