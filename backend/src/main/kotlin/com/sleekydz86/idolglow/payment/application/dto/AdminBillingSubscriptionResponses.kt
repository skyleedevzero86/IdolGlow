package com.sleekydz86.idolglow.payment.application.dto

import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingPlanChange
import com.sleekydz86.idolglow.payment.domain.TossBillingPlanChangeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.domain.isCancelable
import com.sleekydz86.idolglow.payment.domain.isRetryable
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

data class AdminBillingSubscriptionSource(
    val subscription: TossBillingSubscription,
    val email: String?,
    val nickname: String?,
)

@Schema(description = "관리자 Glow Pass 구독 목록 한 줄")
data class AdminBillingSubscriptionRow(
    val subscriptionId: Long,
    val userId: Long,
    val nickname: String?,
    val email: String?,
    val cycleMonths: Int,
    val amount: Long,
    val status: TossBillingSubscriptionStatus,
    val failCount: Int,
    val startedAt: LocalDateTime?,
    val lastChargedAt: LocalDateTime?,
    val nextBillingAt: LocalDateTime?,
    val endsAt: LocalDateTime?,
    val creditAmount: Long,
) {
    companion object {
        fun from(source: AdminBillingSubscriptionSource): AdminBillingSubscriptionRow {
            val subscription = source.subscription
            return AdminBillingSubscriptionRow(
                subscriptionId = subscription.id,
                userId = subscription.userId,
                nickname = source.nickname,
                email = source.email,
                cycleMonths = subscription.cycleMonths,
                amount = subscription.amount,
                status = subscription.status,
                failCount = subscription.failCount,
                startedAt = subscription.createdAt,
                lastChargedAt = subscription.lastChargedAt,
                nextBillingAt = subscription.nextBillingAt,
                endsAt = subscription.endsAt,
                creditAmount = subscription.creditAmount,
            )
        }
    }
}

@Schema(description = "관리자 Glow Pass 구독 상세")
data class AdminBillingSubscriptionDetail(
    val subscription: AdminBillingSubscriptionRow,
    val canScheduleCancel: Boolean,
    val canWithdrawCancel: Boolean,
    val charges: List<AdminBillingChargeRow>,
    val planChanges: List<AdminBillingPlanChangeRow>,
    val cards: List<AdminBillingCardRow>,
)

@Schema(description = "관리자 Glow Pass 결제 회차")
data class AdminBillingChargeRow(
    val chargeId: Long,
    val orderId: String,
    val orderName: String,
    val amount: Long,
    val creditUsed: Long,
    val status: TossBillingChargeStatus,
    val approvedAt: LocalDateTime?,
    val canceledAt: LocalDateTime?,
    val failMessage: String?,
    val cancelable: Boolean,
    val retryable: Boolean,
) {
    companion object {
        fun from(
            charge: TossBillingCharge,
            now: LocalDateTime,
        ): AdminBillingChargeRow =
            AdminBillingChargeRow(
                chargeId = charge.id,
                orderId = charge.orderId,
                orderName = charge.orderName,
                amount = charge.amount,
                creditUsed = charge.creditUsed,
                status = charge.status,
                approvedAt = charge.approvedAt,
                canceledAt = charge.canceledAt,
                failMessage = charge.failMessage,
                cancelable = charge.isCancelable(now),
                retryable = charge.isRetryable(),
            )
    }
}

@Schema(description = "관리자 Glow Pass 이용권 변경 기록")
data class AdminBillingPlanChangeRow(
    val changeId: Long,
    val fromCycleMonths: Int,
    val toCycleMonths: Int,
    val newAmount: Long,
    val creditUsed: Long,
    val creditAdded: Long,
    val cardAmount: Long,
    val status: TossBillingPlanChangeStatus,
    val requestedAt: LocalDateTime?,
) {
    companion object {
        fun from(change: TossBillingPlanChange): AdminBillingPlanChangeRow =
            AdminBillingPlanChangeRow(
                changeId = change.id,
                fromCycleMonths = change.fromCycleMonths,
                toCycleMonths = change.toCycleMonths,
                newAmount = change.newAmount,
                creditUsed = change.creditUsed,
                creditAdded = change.creditAdded,
                cardAmount = change.cardAmount,
                status = change.status,
                requestedAt = change.createdAt,
            )
    }
}

@Schema(description = "관리자 Glow Pass 등록 카드. 끝 4자리만 보여 준다")
data class AdminBillingCardRow(
    val methodId: Long,
    val cardCompany: String?,
    val cardLast4: String?,
    val isDefault: Boolean,
    val active: Boolean,
) {
    companion object {
        private const val LAST_DIGITS = 4

        fun from(method: TossBillingMethod): AdminBillingCardRow =
            AdminBillingCardRow(
                methodId = method.id,
                cardCompany = method.cardCompany,
                cardLast4 = method.cardNumber?.takeLast(LAST_DIGITS),
                isDefault = method.isDefault,
                active = method.active,
            )
    }
}

@Schema(description = "관리자 Glow Pass 회차 영수증 주소")
data class AdminBillingReceiptResponse(
    val url: String,
)

@Schema(description = "관리자 Glow Pass 제어 결과와 바뀐 구독 상세")
data class AdminBillingActionResponse(
    val action: String,
    val resultStatus: String,
    val cardAmount: Long? = null,
    val creditAdded: Long? = null,
    val detail: AdminBillingSubscriptionDetail,
)
