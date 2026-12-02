package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import jakarta.persistence.Column
import jakarta.persistence.Embedded
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.ColumnDefault
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Entity
@Table(
    name = "reservation_slots",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_reservation_slot_product_date_start",
            columnNames = ["product_id", "reservation_date", "start_time"],
        ),
    ],
)
class ReservationSlot(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    val product: Product,
    @Column(name = "reservation_date", nullable = false)
    val reservationDate: LocalDate,
    @Column(name = "start_time", nullable = false)
    val startTime: LocalTime,
    @Column(name = "end_time", nullable = false)
    val endTime: LocalTime,
    @Column(name = "admin_note", columnDefinition = "TEXT")
    var adminNote: String? = null,
) : BaseEntity() {
    @Column(name = "is_booked", nullable = false)
    var isStatusBooked: Boolean = false
        private set

    @Column(name = "hold_reservation_id")
    var holdReservationId: Long? = null
        private set

    @Column(name = "hold_expires_at")
    var holdExpiresAt: LocalDateTime? = null
        private set

    @Enumerated(EnumType.STRING)
    @Column(name = "slot_kind", nullable = false, length = 20)
    @ColumnDefault("'TIME'")
    var slotKind: SlotKind = SlotKind.TIME
        private set

    @Embedded
    var counts: SlotCapacity = SlotCapacity()
        private set

    init {
        val duration = Duration.between(startTime, endTime)
        require(startTime.minute == 0 && endTime.minute == 0) { "예약 슬롯은 정각 단위로만 생성할 수 있습니다." }
        require(startTime.hour in 9..15) { "예약 시작 시간은 09:00부터 15:00 사이여야 합니다." }
        require(endTime == startTime.plusHours(1)) { "예약 슬롯은 정확히 1시간이어야 합니다." }
        require(!duration.isZero && !duration.isNegative) { "예약 종료 시간은 시작 시간보다 늦어야 합니다." }
    }

    fun validateAvailability(
        productId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ) {
        clearExpiredHold(now)
        ReservationSlotState(product.id, isStatusBooked, holdReservationId, holdExpiresAt, reservationDate, startTime)
            .validateAvailability(productId, now)
    }

    fun changeCapacity(newCapacity: Int) {
        counts.change(newCapacity)
        isStatusBooked = counts.isFull()
    }

    fun hold(
        reservationId: Long,
        expiresAt: LocalDateTime,
        now: LocalDateTime = LocalDateTime.now(),
        quantity: Int = 1,
    ) {
        clearExpiredHold(now)
        counts.requireQuantity(quantity)
        if (!counts.isSingle()) {
            counts.hold(quantity)
            return
        }
        if (isStatusBooked) throw CustomException(ReservationExceptionType.SLOT_ALREADY_BOOKED)
        if (holdReservationId != null && holdReservationId != reservationId) {
            throw CustomException(ReservationExceptionType.SLOT_HELD)
        }
        holdReservationId = reservationId
        holdExpiresAt = expiresAt
        counts.setSingle(held = 1, booked = 0)
    }

    fun confirmBooking(
        reservationId: Long,
        now: LocalDateTime = LocalDateTime.now(),
        quantity: Int = 1,
    ) {
        clearExpiredHold(now)
        counts.requireQuantity(quantity)
        if (counts.isSingle()) {
            require(!isStatusBooked) { "이미 예약된 슬롯입니다." }
            require(holdReservationId == reservationId) { "현재 예약이 선점한 슬롯이 아닙니다." }
            require(holdExpiresAt?.isAfter(now) == true) { "슬롯 선점 시간이 이미 만료되었습니다." }
            clearHold()
            counts.setSingle(held = 0, booked = 1)
        } else {
            counts.confirm(quantity)
        }
        isStatusBooked = counts.isFull()
    }

    fun releaseHold(
        reservationId: Long,
        quantity: Int = 1,
    ) {
        counts.requireQuantity(quantity)
        if (!counts.isSingle()) {
            counts.release(quantity)
            return
        }
        if (holdReservationId != reservationId) return
        clearHold()
        counts.setSingle(held = 0, booked = counts.bookedCount)
    }

    fun cancelBooking(quantity: Int = 1) {
        counts.requireQuantity(quantity)
        if (counts.isSingle()) {
            clearHold()
            counts.setSingle(held = 0, booked = 0)
        } else {
            counts.cancel(quantity)
        }
        isStatusBooked = counts.isFull()
    }

    fun updateAdminNote(note: String?) {
        adminNote = note?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun hasExpiredHold(now: LocalDateTime = LocalDateTime.now()): Boolean =
        holdReservationId != null && holdExpiresAt?.isAfter(now) == false

    fun isUnavailableForWaitlistRegistration(now: LocalDateTime = LocalDateTime.now()): Boolean {
        clearExpiredHold(now)
        return if (counts.isSingle()) isStatusBooked || holdReservationId != null else counts.remaining() <= 0
    }

    private fun clearExpiredHold(now: LocalDateTime) {
        if (holdReservationId != null && holdExpiresAt?.isAfter(now) != true) {
            clearHold()
            if (counts.isSingle()) counts.setSingle(held = 0, booked = counts.bookedCount)
        }
    }

    private fun clearHold() {
        holdReservationId = null
        holdExpiresAt = null
    }
}
