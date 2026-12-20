package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.coupon.application.CouponUsageService
import com.sleekydz86.idolglow.coupon.application.dto.CouponPreviewResponse
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.CapacityExceptionType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDateTime

@Service
class ReservationCouponPreviewService(
    private val reservationCommandService: ReservationCommandService,
    private val couponUsageService: CouponUsageService,
) {
    @Transactional(readOnly = true)
    fun preview(
        productId: Long,
        userId: Long,
        quantity: Int,
    ): CouponPreviewResponse {
        if (quantity !in QUANTITY_RANGE) throw CustomException(CapacityExceptionType.QUANTITY_INVALID)
        val now = LocalDateTime.now()
        val unitPrice = reservationCommandService.expectedTotalPrice(productId, userId, now)
        val orderAmount = unitPrice.multiply(BigDecimal.valueOf(quantity.toLong())).toLong()
        return couponUsageService.preview(userId, productId, orderAmount, now)
    }

    companion object {
        private val QUANTITY_RANGE = 1..100
    }
}
