package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.coupon.infrastructure.CouponAnomalyJdbcAdapter
import io.micrometer.core.instrument.MeterRegistry
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger

data class CouponReconcileResult(
    val reconciled: Int,
    val expired: Int,
    val mismatched: Int,
    val staleReserved: Int,
)

@Component
class CouponReconcileScheduler(
    private val couponAnomalyJdbcAdapter: CouponAnomalyJdbcAdapter,
    private val couponReconcileTxService: CouponReconcileTxService,
    meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val mismatchGauge: AtomicInteger = meterRegistry.gauge(METRIC_MISMATCH, AtomicInteger(0))!!
    private val staleGauge: AtomicInteger = meterRegistry.gauge(METRIC_STALE, AtomicInteger(0))!!

    @Scheduled(fixedDelayString = "\${coupon.reconcile-interval-ms:300000}")
    @SchedulerLock(name = "couponReconcile", lockAtLeastFor = "PT10S", lockAtMostFor = "PT5M")
    fun reconcile() {
        reconcile(LocalDateTime.now())
    }

    fun reconcile(now: LocalDateTime): CouponReconcileResult {
        val reconciled = reconcileReserved(now.minusMinutes(GRACE_MINUTES))
        val expired = expireAvailable(now)
        val mismatched = couponAnomalyJdbcAdapter.countUsedWithBrokenPayment()
        val stale = couponAnomalyJdbcAdapter.countStaleReserved(now.minusMinutes(STALE_MINUTES))
        mismatchGauge.set(mismatched)
        staleGauge.set(stale)
        if (mismatched > 0) log.error("쿠폰 사용 상태와 결제 상태 불일치 건수={}", mismatched)
        return CouponReconcileResult(reconciled, expired, mismatched, stale)
    }

    private fun reconcileReserved(cutoff: LocalDateTime): Int =
        couponAnomalyJdbcAdapter.reservedWithClosedPayment(cutoff, BATCH_SIZE).count { row ->
            val paymentId = row.paymentId ?: return@count false
            guarded("사용 예약 대조", row.userCouponId) {
                couponReconcileTxService.reconcileReserved(row.userCouponId, paymentId)
            }
        }

    private fun expireAvailable(now: LocalDateTime): Int =
        couponAnomalyJdbcAdapter.expirableAvailableIds(now, BATCH_SIZE).count { id ->
            guarded("만료 처리", id) { couponReconcileTxService.expireAvailable(id) }
        }

    private fun guarded(
        action: String,
        userCouponId: Long,
        work: () -> Boolean,
    ): Boolean =
        runCatching(work)
            .onFailure { log.warn("쿠폰 {} 실패 userCouponId={}", action, userCouponId, it) }
            .getOrDefault(false)

    companion object {
        const val METRIC_MISMATCH = "idolglow.coupon.mismatch"
        const val METRIC_STALE = "idolglow.coupon.reserved.stale"
        const val STALE_MINUTES = 30L
        private const val GRACE_MINUTES = 1L
        private const val BATCH_SIZE = 200
    }
}
