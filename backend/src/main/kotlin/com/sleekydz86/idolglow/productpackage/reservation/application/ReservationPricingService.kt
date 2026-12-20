package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.coupon.application.CouponUsageService
import com.sleekydz86.idolglow.coupon.application.dto.CouponQuote
import com.sleekydz86.idolglow.payment.application.MembershipQuery
import com.sleekydz86.idolglow.productpackage.product.application.ProductEventCalendar
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.reservationStartPrice
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime

@Component
class ReservationPricingService(
    private val membershipQuery: MembershipQuery,
    private val productEventCalendar: ProductEventCalendar,
    private val couponUsageService: CouponUsageService,
) {
    internal fun membershipPricing(
        product: Product,
        command: CreateReservationCommand,
        at: LocalDateTime,
    ): ReservationPricing {
        val startPrice = product.reservationStartPrice(productEventCalendar.today())
        val member = membershipQuery.isActive(command.userId, at)
        val unitPrice = priceFor(startPrice, member)
        val quantity = BigDecimal.valueOf(command.quantity.toLong())
        val orderAmount = unitPrice.multiply(quantity).setScale(2)
        return ReservationPricing(
            listPrice = product.totalPrice.multiply(quantity).setScale(2),
            eventDiscount = product.totalPrice.subtract(startPrice).max(BigDecimal.ZERO).multiply(quantity).setScale(2),
            membershipDiscount = startPrice.subtract(unitPrice).max(BigDecimal.ZERO).multiply(quantity).setScale(2),
            orderAmount = orderAmount,
            payAmount = orderAmount,
            member = member,
        )
    }

    internal fun applyCoupon(
        product: Product,
        command: CreateReservationCommand,
        pricing: ReservationPricing,
        now: LocalDateTime,
    ): ReservationPricing {
        val quote =
            command.userCouponId?.let {
                couponUsageService.lockAndQuote(it, command.userId, product.id, pricing.orderAmount.toLong(), now)
            }
        val couponDiscount = BigDecimal.valueOf(quote?.discount ?: 0L).setScale(2)
        val payAmount = pricing.orderAmount.subtract(couponDiscount)
        if (payAmount.compareTo(command.totalPrice) != 0) {
            throw IllegalArgumentException(
                "상품 ${product.id}의 총금액이 일치하지 않습니다. requested=${command.totalPrice} " +
                    "expected=$payAmount member=${pricing.member} quantity=${command.quantity} " +
                    "coupon=${command.userCouponId}",
            )
        }
        return pricing.copy(couponDiscount = couponDiscount, payAmount = payAmount, quote = quote)
    }

    fun expectedSlotPrice(
        product: Product,
        userId: Long,
        at: LocalDateTime,
    ): ExpectedSlotPrice {
        val startPrice = product.reservationStartPrice(productEventCalendar.today())
        val member = membershipQuery.isActive(userId, at)
        return ExpectedSlotPrice(
            totalPrice = priceFor(startPrice, member),
            memberPrice = priceFor(startPrice, true),
            membershipApplied = member,
        )
    }

    private fun priceFor(
        startPrice: BigDecimal,
        member: Boolean,
    ): BigDecimal =
        if (member) {
            startPrice.multiply(MEMBER_PRICE_RATE).setScale(0, RoundingMode.HALF_UP).setScale(2)
        } else {
            startPrice
        }

    companion object {
        private val MEMBER_PRICE_RATE = BigDecimal("0.9")
    }
}

internal data class ReservationPricing(
    val listPrice: BigDecimal,
    val eventDiscount: BigDecimal,
    val membershipDiscount: BigDecimal,
    val orderAmount: BigDecimal,
    val payAmount: BigDecimal,
    val member: Boolean,
    val couponDiscount: BigDecimal = BigDecimal.ZERO,
    val quote: CouponQuote? = null,
)
