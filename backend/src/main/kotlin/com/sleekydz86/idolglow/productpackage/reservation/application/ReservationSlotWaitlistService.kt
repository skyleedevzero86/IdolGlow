package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.notification.application.NotificationCommandService
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.SlotWaitlistEntryResponse
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationOccupancyRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotWaitlistEntry
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationJpaRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotWaitlistJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional
@Service
class ReservationSlotWaitlistService(
    private val reservationSlotJpaRepository: ReservationSlotJpaRepository,
    private val reservationSlotWaitlistJpaRepository: ReservationSlotWaitlistJpaRepository,
    private val reservationJpaRepository: ReservationJpaRepository,
    private val notificationCommandService: NotificationCommandService,
    private val occupancyRepository: ReservationOccupancyRepository,
) {
    fun register(
        userId: Long,
        productId: Long,
        reservationSlotId: Long,
    ): SlotWaitlistEntryResponse {
        val slot =
            reservationSlotJpaRepository.findByIdForUpdate(reservationSlotId)
                ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다: $reservationSlotId")
        require(slot.product.id == productId) { "해당 슬롯은 상품 ID $productId 에 속하지 않습니다." }

        val now = LocalDateTime.now()
        require(isFull(slot, now)) {
            "예약 가능한 슬롯에는 웨이팅을 등록할 수 없습니다."
        }

        val activeStatuses = listOf(ReservationStatus.PENDING, ReservationStatus.BOOKED)
        require(
            !reservationJpaRepository.existsByUserIdAndReservationSlotIdAndStatusIn(
                userId,
                reservationSlotId,
                activeStatuses,
            ),
        ) {
            "이미 해당 시간에 진행 중인 예약이 있습니다."
        }

        require(!reservationSlotWaitlistJpaRepository.existsByUserIdAndReservationSlotId(userId, reservationSlotId)) {
            "이미 웨이팅에 등록되어 있습니다."
        }

        val saved =
            reservationSlotWaitlistJpaRepository.save(
                ReservationSlotWaitlistEntry(
                    userId = userId,
                    reservationSlot = slot,
                ),
            )
        return SlotWaitlistEntryResponse.from(saved)
    }

    fun unregister(
        userId: Long,
        productId: Long,
        reservationSlotId: Long,
    ) {
        val slot =
            reservationSlotJpaRepository.findWithProductById(reservationSlotId)
                ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다: $reservationSlotId")
        require(slot.product.id == productId) { "해당 슬롯은 상품 ID $productId 에 속하지 않습니다." }

        val removed = reservationSlotWaitlistJpaRepository.deleteByUserIdAndReservationSlotId(userId, reservationSlotId)
        require(removed > 0) { "웨이팅 등록을 찾을 수 없습니다." }
    }

    fun findMine(userId: Long): List<SlotWaitlistEntryResponse> =
        reservationSlotWaitlistJpaRepository
            .findAllByUserIdOrderByCreatedAtDesc(userId)
            .map { SlotWaitlistEntryResponse.from(it) }

    fun notifyWaitersForReleasedSlot(reservationSlotId: Long) {
        val slot = reservationSlotJpaRepository.findWithProductById(reservationSlotId) ?: return
        val now = LocalDateTime.now()
        if (isFull(slot, now)) {
            return
        }

        val entries =
            reservationSlotWaitlistJpaRepository.findAllByReservationSlotIdOrderByCreatedAtAsc(
                reservationSlotId,
            )
        if (entries.isEmpty()) {
            return
        }

        val product = slot.product
        val dateStr = IdolGlowDateTimes.toDisplay(slot.reservationDate).orEmpty()
        val timeStr =
            "${IdolGlowDateTimes.toDisplay(slot.startTime)}~${IdolGlowDateTimes.toDisplay(slot.endTime)}"
        val message = "\"${product.name}\" $dateStr $timeStr 에 빈자리가 생겼습니다. 지금 예약해 보세요."

        entries.forEach { entry ->
            notificationCommandService.create(
                userId = entry.userId,
                type = NotificationType.RESERVATION_SLOT_AVAILABLE,
                title = "예약 가능 알림",
                message = message,
                link = "/products/${product.id}",
            )
        }
        reservationSlotWaitlistJpaRepository.deleteByReservationSlotId(reservationSlotId)
    }

    fun clearWaitlistForSlot(reservationSlotId: Long) {
        reservationSlotWaitlistJpaRepository.deleteByReservationSlotId(reservationSlotId)
    }

    private fun isFull(
        slot: ReservationSlot,
        now: LocalDateTime,
    ): Boolean {
        val occupied = if (slot.counts.isSingle()) 0 else occupancyRepository.sumOccupiedQuantity(slot.id, now)
        return slot.isUnavailableForWaitlistRegistration(now, occupied)
    }
}
