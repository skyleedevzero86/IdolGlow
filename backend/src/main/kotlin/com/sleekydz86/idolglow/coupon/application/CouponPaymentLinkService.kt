package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.domain.UserCouponStatus
import com.sleekydz86.idolglow.coupon.infrastructure.CouponHistoryJpaRepository
import com.sleekydz86.idolglow.coupon.infrastructure.UserCouponJpaRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(propagation = Propagation.MANDATORY)
class CouponPaymentLinkService(
    private val userCouponJpaRepository: UserCouponJpaRepository,
    private val couponHistoryJpaRepository: CouponHistoryJpaRepository,
    private val couponHistoryRecorder: CouponHistoryRecorder,
    private val meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    internal var clock: Clock = Clock.systemDefaultZone()

    fun onPaymentClosed(
        reservationId: Long,
        paymentId: Long,
        reason: String,
    ) {
        val userCoupon = userCouponJpaRepository.findByReservationIdForUpdate(reservationId) ?: return
        val before = userCoupon.status
        val now = LocalDateTime.now(clock)
        if (!userCoupon.release(paymentId, now)) {
            logSkipped("반환", userCoupon, paymentId)
            return
        }
        record(userCoupon, CouponHistoryEvent.RELEASED, before, CouponEventRef(reservationId, paymentId), now, reason)
        meterRegistry.counter(METRIC_RESTORE, "kind", "RELEASED").increment()
    }

    fun onPaymentSucceeded(
        reservationId: Long,
        paymentId: Long,
    ) {
        val userCoupon = userCouponJpaRepository.findByReservationIdForUpdate(reservationId) ?: return
        val before = userCoupon.status
        val now = LocalDateTime.now(clock)
        if (!markUsedOrReport(userCoupon, reservationId, paymentId, now)) return
        record(userCoupon, CouponHistoryEvent.USED, before, CouponEventRef(reservationId, paymentId), now, null)
        meterRegistry.counter(METRIC_REDEEM, "outcome", "USED").increment()
    }

    private fun markUsedOrReport(
        userCoupon: UserCoupon,
        reservationId: Long,
        paymentId: Long,
        now: LocalDateTime,
    ): Boolean =
        try {
            userCoupon.markUsed(paymentId, now)
        } catch (error: CustomException) {
            log.error(
                "쿠폰 사용 처리 불일치 userCouponId={} reservationId={} paymentId={} status={}",
                userCoupon.id,
                reservationId,
                paymentId,
                userCoupon.status,
                error,
            )
            meterRegistry.counter(METRIC_REDEEM, "outcome", "MISMATCH").increment()
            false
        }

    fun onRefunded(
        reservationId: Long,
        paymentId: Long,
        refundId: Long,
    ) {
        val userCoupon = userCouponJpaRepository.findByReservationIdForUpdate(reservationId) ?: return
        val restoredBefore =
            couponHistoryJpaRepository.existsByUserCouponIdAndEventTypeAndPaymentIdAndRefundId(
                userCoupon.id,
                CouponHistoryEvent.RESTORED,
                paymentId,
                refundId,
            )
        val before = userCoupon.status
        val now = LocalDateTime.now(clock)
        if (restoredBefore || !userCoupon.restoreAfterRefund(paymentId, now)) {
            logSkipped("환불 복원", userCoupon, paymentId)
            return
        }
        val ref = CouponEventRef(reservationId, paymentId, refundId)
        record(userCoupon, CouponHistoryEvent.RESTORED, before, ref, now, null)
        meterRegistry.counter(METRIC_RESTORE, "kind", userCoupon.status.name).increment()
    }

    fun reconcileReserved(
        userCouponId: Long,
        paymentId: Long,
        succeeded: Boolean,
    ): Boolean {
        val userCoupon =
            userCouponJpaRepository
                .findByIdForUpdate(userCouponId)
                ?.takeIf { it.status == UserCouponStatus.RESERVED && it.paymentId == paymentId }
                ?: return false
        val before = userCoupon.status
        val reservationId = userCoupon.reservationId ?: 0L
        val now = LocalDateTime.now(clock)
        if (succeeded) userCoupon.markUsed(paymentId, now) else userCoupon.release(paymentId, now)
        val reason = if (succeeded) "결제 승인 확인" else "결제 종료 확인"
        record(userCoupon, CouponHistoryEvent.RECONCILED, before, CouponEventRef(reservationId, paymentId), now, reason)
        meterRegistry.counter(METRIC_RESTORE, "kind", "RECONCILED").increment()
        return true
    }

    fun expireAvailable(userCouponId: Long): Boolean {
        val userCoupon = userCouponJpaRepository.findByIdForUpdate(userCouponId) ?: return false
        val now = LocalDateTime.now(clock)
        val expired = userCoupon.expire(now)
        if (expired) {
            record(userCoupon, CouponHistoryEvent.EXPIRED, UserCouponStatus.AVAILABLE, CouponEventRef(), now, null)
        }
        return expired
    }

    private fun record(
        userCoupon: UserCoupon,
        event: CouponHistoryEvent,
        before: UserCouponStatus,
        ref: CouponEventRef,
        now: LocalDateTime,
        reason: String?,
    ) {
        couponHistoryRecorder.record(userCoupon, event, before, ref, CouponHistoryRecorder.SYSTEM, now, reason)
    }

    private fun logSkipped(
        action: String,
        userCoupon: UserCoupon,
        paymentId: Long,
    ) {
        log.info(
            "쿠폰 {} 건너뜀 userCouponId={} paymentId={} 묶인결제={} status={}",
            action,
            userCoupon.id,
            paymentId,
            userCoupon.paymentId,
            userCoupon.status,
        )
    }

    companion object {
        const val METRIC_REDEEM = "idolglow.coupon.redeem"
        const val METRIC_RESTORE = "idolglow.coupon.restore"
    }
}
