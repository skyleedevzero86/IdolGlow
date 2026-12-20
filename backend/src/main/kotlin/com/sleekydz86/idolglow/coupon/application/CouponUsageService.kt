package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.application.dto.CouponPreviewItem
import com.sleekydz86.idolglow.coupon.application.dto.CouponPreviewResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponQuote
import com.sleekydz86.idolglow.coupon.application.dto.CouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponSnapshot
import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.infrastructure.UserCouponJpaRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
@Transactional(propagation = Propagation.MANDATORY)
class CouponUsageService(
    private val userCouponJpaRepository: UserCouponJpaRepository,
    private val couponHistoryRecorder: CouponHistoryRecorder,
    private val objectMapper: ObjectMapper,
) {
    fun lockAndQuote(
        userCouponId: Long,
        userId: Long,
        productId: Long,
        orderAmount: Long,
        now: LocalDateTime,
    ): CouponQuote {
        val userCoupon =
            userCouponJpaRepository.findByIdForUpdate(userCouponId)
                ?: throw CustomException(CouponExceptionType.NOT_FOUND)
        return quote(userCoupon, userId, productId, orderAmount, now)
    }

    fun bind(
        quote: CouponQuote,
        reservationId: Long,
        paymentId: Long,
        userId: Long,
        now: LocalDateTime,
    ) {
        val userCoupon =
            userCouponJpaRepository.findByIdForUpdate(quote.userCouponId)
                ?: throw CustomException(CouponExceptionType.NOT_FOUND)
        val before = userCoupon.status
        userCoupon.reserve(reservationId, paymentId)
        val ref = CouponEventRef(reservationId, paymentId)
        couponHistoryRecorder.record(
            userCoupon,
            CouponHistoryEvent.RESERVED,
            before,
            ref,
            CouponHistoryRecorder.user(userId),
            now,
        )
    }

    @Transactional(readOnly = true)
    fun preview(
        userId: Long,
        productId: Long,
        orderAmount: Long,
        now: LocalDateTime,
    ): CouponPreviewResponse {
        val items =
            userCouponJpaRepository.findAvailable(userId, now).map { userCoupon ->
                try {
                    val quote = quote(userCoupon, userId, productId, orderAmount, now)
                    previewItem(userCoupon, null, quote.discount, quote.payAmount)
                } catch (error: CustomException) {
                    previewItem(userCoupon, error.getExceptionType().errorCode, 0, orderAmount)
                }
            }
        return CouponPreviewResponse(orderAmount, items.sortedWith(compareBy({ !it.usable }, { -it.discount })))
    }

    private fun quote(
        userCoupon: UserCoupon,
        userId: Long,
        productId: Long,
        orderAmount: Long,
        now: LocalDateTime,
    ): CouponQuote {
        userCoupon.assertUsableBy(userId, productId, now)
        val policy = userCoupon.coupon.policy
        if (!policy.meetsMinimum(orderAmount)) throw CustomException(CouponExceptionType.MIN_ORDER)
        val discount = policy.discountFor(orderAmount)
        val payAmount = orderAmount - discount
        if (payAmount < MIN_PAYMENT_AMOUNT) throw CustomException(CouponExceptionType.AMOUNT_TOO_LOW)
        val coupon = userCoupon.coupon
        val snapshot =
            CouponSnapshot(
                couponId = coupon.id,
                userCouponId = userCoupon.id,
                name = coupon.name,
                discountType = policy.discountType,
                discountValue = policy.discountValue,
                maxDiscountAmount = policy.maxDiscountAmount,
                minOrderAmount = policy.minOrderAmount,
                orderAmount = orderAmount,
                discount = discount,
            )
        return CouponQuote(
            userCoupon.id,
            orderAmount,
            discount,
            payAmount,
            snapshot,
            objectMapper.writeValueAsString(snapshot),
        )
    }

    private fun previewItem(
        userCoupon: UserCoupon,
        reason: String?,
        discount: Long,
        payAmount: Long,
    ): CouponPreviewItem =
        CouponPreviewItem(
            userCouponId = userCoupon.id,
            coupon = CouponResponse.from(userCoupon.coupon),
            expiresAt = userCoupon.expiresAt,
            usable = reason == null,
            reason = reason,
            discount = discount,
            payAmount = payAmount,
        )

    companion object {
        const val MIN_PAYMENT_AMOUNT = 1L
    }
}
