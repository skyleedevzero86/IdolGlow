package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.infrastructure.CouponAnomalyJdbcAdapter
import com.sleekydz86.idolglow.coupon.infrastructure.CouponPaymentRow
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

data class CouponAnomalyResponse(
    val mismatched: List<CouponPaymentRow>,
    val staleReserved: List<CouponPaymentRow>,
    val unreconciled: List<CouponPaymentRow>,
)

@Service
class CouponAnomalyService(
    private val couponAnomalyJdbcAdapter: CouponAnomalyJdbcAdapter,
) {
    @Transactional(readOnly = true)
    fun list(now: LocalDateTime = LocalDateTime.now()): CouponAnomalyResponse =
        CouponAnomalyResponse(
            mismatched = couponAnomalyJdbcAdapter.usedWithBrokenPayment(LIMIT),
            staleReserved = couponAnomalyJdbcAdapter.staleReserved(now.minusMinutes(STALE_MINUTES), LIMIT),
            unreconciled = couponAnomalyJdbcAdapter.reservedWithClosedPayment(now, LIMIT),
        )

    companion object {
        private const val LIMIT = 100
        private const val STALE_MINUTES = 30L
    }
}
