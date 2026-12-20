package com.sleekydz86.idolglow.productpackage.reservation.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.payment.adapter.graphql.PaymentGraphQlResponse
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.ReservationCreatedResponse

data class ReservationCreatedGraphQlResponse(
    val id: String,
    val status: String,
    val expiresAt: String?,
    val payment: PaymentGraphQlResponse,
    val resumed: Boolean,
    val previousTotalPrice: String?,
    val orderAmount: String?,
    val couponDiscount: String,
    val userCouponId: String?,
) {
    companion object {
        fun from(response: ReservationCreatedResponse): ReservationCreatedGraphQlResponse =
            ReservationCreatedGraphQlResponse(
                id = response.id.asGraphQlId(),
                status = response.status.name,
                expiresAt = response.expiresAt.asGraphQlValue(),
                payment = PaymentGraphQlResponse.from(response),
                resumed = response.resumed,
                previousTotalPrice = response.previousTotalPrice?.stripTrailingZeros()?.toPlainString(),
                orderAmount = response.orderAmount?.stripTrailingZeros()?.toPlainString(),
                couponDiscount = response.couponDiscount.stripTrailingZeros().toPlainString(),
                userCouponId = response.userCouponId?.asGraphQlId(),
            )
    }
}
