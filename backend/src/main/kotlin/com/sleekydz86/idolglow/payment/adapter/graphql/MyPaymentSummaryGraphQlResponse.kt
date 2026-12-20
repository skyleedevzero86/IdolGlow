package com.sleekydz86.idolglow.payment.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlNumber
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.payment.application.dto.MyPagePaymentSummaryResponse

data class MyPaymentSummaryGraphQlResponse(
    val paymentId: String,
    val reservationId: String,
    val productId: String,
    val productName: String,
    val provider: String,
    val paymentReference: String,
    val amount: String,
    val cancelAmount: String,
    val status: String,
    val failureReason: String?,
    val approvedAt: String?,
    val failedAt: String?,
    val canceledAt: String?,
    val visitDate: String,
    val visitStartTime: String,
    val visitEndTime: String,
    val canCancel: Boolean,
    val cancelDeadlineAt: String?,
    val receiptAvailable: Boolean,
    val orderId: String,
    val gatewayMethod: String?,
    val cardCompany: String?,
    val orderAmount: String,
    val couponDiscount: String,
) {
    companion object {
        fun from(response: MyPagePaymentSummaryResponse): MyPaymentSummaryGraphQlResponse =
            MyPaymentSummaryGraphQlResponse(
                paymentId = response.paymentId.asGraphQlId(),
                reservationId = response.reservationId.asGraphQlId(),
                productId = response.productId.asGraphQlId(),
                productName = response.productName,
                provider = response.provider.name,
                paymentReference = response.paymentReference,
                amount = response.amount.asGraphQlNumber(),
                cancelAmount = response.cancelAmount.asGraphQlNumber(),
                status = response.status.name,
                failureReason = response.failureReason,
                approvedAt = response.approvedAt.asGraphQlValue(),
                failedAt = response.failedAt.asGraphQlValue(),
                canceledAt = response.canceledAt.asGraphQlValue(),
                visitDate = requireNotNull(response.visitDate.asGraphQlValue()),
                visitStartTime = requireNotNull(response.visitStartTime.asGraphQlValue()),
                visitEndTime = requireNotNull(response.visitEndTime.asGraphQlValue()),
                canCancel = response.canCancel,
                cancelDeadlineAt = response.cancelDeadlineAt.asGraphQlValue(),
                receiptAvailable = response.receiptAvailable,
                orderId = response.orderId,
                gatewayMethod = response.gatewayMethod,
                cardCompany = response.cardCompany,
                orderAmount = response.orderAmount.asGraphQlNumber(),
                couponDiscount = response.couponDiscount.asGraphQlNumber(),
            )
    }
}
