package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductSaleExceptionType
import com.sleekydz86.idolglow.notification.application.AdminNotificationPublisher
import com.sleekydz86.idolglow.notification.application.NotificationCommandService
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.payment.application.dto.SaleCheckedPayment
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentProvider
import com.sleekydz86.idolglow.payment.domain.PaymentRepository
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSaleStatus
import com.sleekydz86.idolglow.productpackage.product.domain.saleStatus
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationSlotWaitlistService
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationCancelReason
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional
@Service
class ReservationPaymentService(
    private val paymentRepository: PaymentRepository,
    private val reservationRepository: ReservationRepository,
    private val reservationCommandService: ReservationCommandService,
    private val notificationCommandService: NotificationCommandService,
    private val reservationSlotWaitlistService: ReservationSlotWaitlistService,
    private val paymentNotificationMailService: PaymentNotificationMailService,
    private val paymentRefundService: PaymentRefundService,
    private val reservationPaymentLock: ReservationPaymentLock,
    private val couponPaymentHook: CouponPaymentHook,
    private val adminNotificationPublisher: AdminNotificationPublisher = AdminNotificationPublisher.NONE,
) {
    fun requireMockPayment(paymentReference: String) {
        val payment =
            paymentRepository.findByPaymentReference(paymentReference)
                ?: throw IllegalArgumentException("결제를 찾을 수 없습니다: $paymentReference")
        require(payment.provider == PaymentProvider.MOCK) {
            "모의 웹훅은 MOCK 결제만 처리할 수 있습니다. paymentReference=$paymentReference, provider=${payment.provider}"
        }
    }

    fun handlePaymentSucceeded(paymentReference: String): Payment {
        val (_, payment) = reservationPaymentLock.lockByPaymentReference(paymentReference)
        return finalizeAfterGatewaySuccess(payment)
    }

    fun handleMockPaymentSucceeded(paymentReference: String): SaleCheckedPayment {
        val (_, payment) = reservationPaymentLock.lockByPaymentReference(paymentReference)
        val failed = failIfSaleClosed(payment)
        if (failed != null) {
            return SaleCheckedPayment(failed, saleClosed = true)
        }
        return SaleCheckedPayment(finalizeAfterGatewaySuccess(payment), saleClosed = false)
    }

    fun failIfSaleClosed(
        payment: Payment,
        now: LocalDateTime = LocalDateTime.now(),
    ): Payment? {
        val onSale =
            payment.reservation.reservationSlot.product
                .saleStatus(now) == ProductSaleStatus.ON_SALE
        return when {
            onSale -> null
            payment.status == PaymentStatus.PENDING -> handlePaymentFailed(payment.paymentReference, SALE_CLOSED_REASON)
            payment.status == PaymentStatus.FAILED -> throw CustomException(ProductSaleExceptionType.NOT_ON_SALE)
            else -> null
        }
    }

    fun finalizeAfterGatewaySuccess(payment: Payment): Payment {
        val reservation = findReservationForUpdate(payment.reservation.id)
        val now = LocalDateTime.now()

        if (payment.status == PaymentStatus.SUCCEEDED && reservation.status == ReservationStatus.BOOKED) {
            return payment
        }

        require(
            payment.status == PaymentStatus.PENDING ||
                payment.status == PaymentStatus.CONFIRMING ||
                payment.status == PaymentStatus.SUCCEEDED,
        ) {
            "결제는 ${payment.status} 상태에서 확정할 수 없습니다."
        }

        if (reservation.status == ReservationStatus.CANCELED) {
            return refundCanceledReservationIfSucceeded(payment, reservation)
        }

        if (reservation.isExpired(now)) {
            if (payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.CONFIRMING) {
                payment.markExpired(now)
            } else {
                couponPaymentHook.sync(payment)
                paymentRefundService.refundAfterExpiredReservation(payment, reservation)
            }
            reservationCommandService.expirePendingReservation(reservation.id, now)
            return payment
        }

        if (payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.CONFIRMING) {
            payment.markSucceeded(now)
        }
        couponPaymentHook.sync(payment)

        if (reservation.status != ReservationStatus.BOOKED) {
            reservationCommandService.confirmReservation(reservation.id)
        }

        paymentNotificationMailService.sendSucceeded(payment)
        adminNotificationPublisher.publish(PaymentAdminNotifications.completed(payment.amount, payment.orderId))

        return payment
    }

    fun handlePaymentFailed(
        paymentReference: String,
        reason: String,
    ): Payment {
        val (reservation, payment) = reservationPaymentLock.lockByPaymentReference(paymentReference)

        if (payment.status in setOf(PaymentStatus.FAILED, PaymentStatus.CANCELED, PaymentStatus.EXPIRED) &&
            reservation.status == ReservationStatus.CANCELED
        ) {
            return payment
        }

        require(
            payment.status == PaymentStatus.PENDING ||
                payment.status == PaymentStatus.CONFIRMING ||
                payment.status == PaymentStatus.FAILED,
        ) {
            "결제 $paymentReference 는 ${payment.status} 상태에서 실패 처리할 수 없습니다."
        }

        if (payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.CONFIRMING) {
            payment.markFailed(reason)
        }
        couponPaymentHook.sync(payment)

        if (reservation.status != ReservationStatus.CANCELED) {
            reservation.cancel(ReservationCancelReason.PAYMENT_FAILED)
            notificationCommandService.create(
                userId = reservation.userId,
                type = NotificationType.PAYMENT_FAILED,
                title = "결제 실패",
                message = "예약 #${reservation.id} 결제에 실패했습니다.",
                link = "/reservations/${reservation.id}",
            )
            reservationSlotWaitlistService.notifyWaitersForReleasedSlot(reservation.reservationSlot.id)
        }

        paymentNotificationMailService.sendFailed(payment)

        return payment
    }

    fun handlePaymentCanceled(
        paymentReference: String,
        reason: String,
    ): Payment {
        val (reservation, payment) = reservationPaymentLock.lockByPaymentReference(paymentReference)

        if (payment.status in setOf(PaymentStatus.FAILED, PaymentStatus.CANCELED, PaymentStatus.EXPIRED) &&
            reservation.status == ReservationStatus.CANCELED
        ) {
            return payment
        }

        require(
            payment.status == PaymentStatus.PENDING ||
                payment.status == PaymentStatus.CONFIRMING ||
                payment.status == PaymentStatus.CANCELED,
        ) {
            "결제 $paymentReference 는 ${payment.status} 상태에서 취소 처리할 수 없습니다."
        }

        if (payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.CONFIRMING) {
            payment.markCanceled(reason)
        }
        couponPaymentHook.sync(payment)

        if (reservation.status != ReservationStatus.CANCELED) {
            reservation.cancel(ReservationCancelReason.PAYMENT_FAILED)
            notificationCommandService.create(
                userId = reservation.userId,
                type = NotificationType.PAYMENT_FAILED,
                title = "결제 취소",
                message = "예약 #${reservation.id} 결제가 취소되었습니다.",
                link = "/reservations/${reservation.id}",
            )
            reservationSlotWaitlistService.notifyWaitersForReleasedSlot(reservation.reservationSlot.id)
        }

        paymentNotificationMailService.sendCanceled(payment)

        return payment
    }

    private fun refundCanceledReservationIfSucceeded(
        payment: Payment,
        reservation: Reservation,
    ): Payment {
        if (payment.status != PaymentStatus.SUCCEEDED) {
            throw IllegalStateException("취소된 예약은 확정할 수 없습니다.")
        }
        couponPaymentHook.sync(payment)
        paymentRefundService.refundAfterExpiredReservation(payment, reservation)
        return payment
    }

    fun lockReservationThenPaymentByOrderId(orderId: String): Payment? = reservationPaymentLock.lockByOrderId(orderId)

    private fun findReservationForUpdate(reservationId: Long) =
        reservationRepository.findByIdForUpdate(reservationId)
            ?: throw IllegalArgumentException("예약을 찾을 수 없습니다: $reservationId")
}

private const val SALE_CLOSED_REASON = "판매 기간이 끝나 결제를 승인하지 않았습니다."
