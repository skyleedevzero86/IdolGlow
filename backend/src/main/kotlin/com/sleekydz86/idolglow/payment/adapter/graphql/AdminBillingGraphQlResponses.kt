package com.sleekydz86.idolglow.payment.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingActionResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingCardRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingChargeRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingPlanChangeRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionDetail
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionRow
import com.sleekydz86.idolglow.payment.application.dto.PlanChangePreviewResponse
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus

data class AdminBillingSubscriptionPageGraphQlResponse(
    val items: List<AdminBillingSubscriptionRowGraphQlResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Int,
    val totalPages: Int,
    val hasNext: Boolean,
) {
    companion object {
        fun from(result: OffsetPageResult<AdminBillingSubscriptionRow>) =
            AdminBillingSubscriptionPageGraphQlResponse(
                items = result.items.map(AdminBillingSubscriptionRowGraphQlResponse::from),
                page = result.page,
                size = result.size,
                totalElements = result.totalElements.toInt(),
                totalPages = result.totalPages,
                hasNext = result.hasNext,
            )
    }
}

data class AdminBillingSubscriptionRowGraphQlResponse(
    val subscriptionId: String,
    val userId: String,
    val nickname: String?,
    val email: String?,
    val cycleMonths: Int,
    val amount: String,
    val status: TossBillingSubscriptionStatus,
    val failCount: Int,
    val startedAt: String?,
    val lastChargedAt: String?,
    val nextBillingAt: String?,
    val endsAt: String?,
    val creditAmount: String,
) {
    companion object {
        fun from(row: AdminBillingSubscriptionRow) =
            AdminBillingSubscriptionRowGraphQlResponse(
                subscriptionId = row.subscriptionId.asGraphQlId(),
                userId = row.userId.asGraphQlId(),
                nickname = row.nickname,
                email = row.email,
                cycleMonths = row.cycleMonths,
                amount = row.amount.toString(),
                status = row.status,
                failCount = row.failCount,
                startedAt = row.startedAt.asGraphQlValue(),
                lastChargedAt = row.lastChargedAt.asGraphQlValue(),
                nextBillingAt = row.nextBillingAt.asGraphQlValue(),
                endsAt = row.endsAt.asGraphQlValue(),
                creditAmount = row.creditAmount.toString(),
            )
    }
}

data class AdminBillingSubscriptionDetailGraphQlResponse(
    val subscription: AdminBillingSubscriptionRowGraphQlResponse,
    val canScheduleCancel: Boolean,
    val canWithdrawCancel: Boolean,
    val charges: List<AdminBillingChargeGraphQlResponse>,
    val planChanges: List<AdminBillingPlanChangeGraphQlResponse>,
    val cards: List<AdminBillingCardGraphQlResponse>,
) {
    companion object {
        fun from(detail: AdminBillingSubscriptionDetail) =
            AdminBillingSubscriptionDetailGraphQlResponse(
                subscription = AdminBillingSubscriptionRowGraphQlResponse.from(detail.subscription),
                canScheduleCancel = detail.canScheduleCancel,
                canWithdrawCancel = detail.canWithdrawCancel,
                charges = detail.charges.map(AdminBillingChargeGraphQlResponse::from),
                planChanges = detail.planChanges.map(AdminBillingPlanChangeGraphQlResponse::from),
                cards = detail.cards.map(AdminBillingCardGraphQlResponse::from),
            )
    }
}

data class AdminBillingChargeGraphQlResponse(
    val chargeId: String,
    val orderId: String,
    val orderName: String,
    val amount: String,
    val creditUsed: String,
    val status: String,
    val approvedAt: String?,
    val canceledAt: String?,
    val failMessage: String?,
    val cancelable: Boolean,
    val retryable: Boolean,
) {
    companion object {
        fun from(row: AdminBillingChargeRow) =
            AdminBillingChargeGraphQlResponse(
                chargeId = row.chargeId.asGraphQlId(),
                orderId = row.orderId,
                orderName = row.orderName,
                amount = row.amount.toString(),
                creditUsed = row.creditUsed.toString(),
                status = row.status.name,
                approvedAt = row.approvedAt.asGraphQlValue(),
                canceledAt = row.canceledAt.asGraphQlValue(),
                failMessage = row.failMessage,
                cancelable = row.cancelable,
                retryable = row.retryable,
            )
    }
}

data class AdminBillingPlanChangeGraphQlResponse(
    val changeId: String,
    val fromCycleMonths: Int,
    val toCycleMonths: Int,
    val newAmount: String,
    val creditUsed: String,
    val creditAdded: String,
    val cardAmount: String,
    val status: String,
    val requestedAt: String?,
) {
    companion object {
        fun from(row: AdminBillingPlanChangeRow) =
            AdminBillingPlanChangeGraphQlResponse(
                changeId = row.changeId.asGraphQlId(),
                fromCycleMonths = row.fromCycleMonths,
                toCycleMonths = row.toCycleMonths,
                newAmount = row.newAmount.toString(),
                creditUsed = row.creditUsed.toString(),
                creditAdded = row.creditAdded.toString(),
                cardAmount = row.cardAmount.toString(),
                status = row.status.name,
                requestedAt = row.requestedAt.asGraphQlValue(),
            )
    }
}

data class AdminBillingCardGraphQlResponse(
    val methodId: String,
    val cardCompany: String?,
    val cardLast4: String?,
    val isDefault: Boolean,
    val active: Boolean,
) {
    companion object {
        fun from(row: AdminBillingCardRow) =
            AdminBillingCardGraphQlResponse(
                methodId = row.methodId.asGraphQlId(),
                cardCompany = row.cardCompany,
                cardLast4 = row.cardLast4,
                isDefault = row.isDefault,
                active = row.active,
            )
    }
}

data class AdminBillingPlanChangePreviewGraphQlResponse(
    val currentCycleMonths: Int,
    val newCycleMonths: Int,
    val remainingDays: Int,
    val remainingValue: String,
    val newAmount: String,
    val creditUsed: String,
    val cardAmount: String,
    val creditAdded: String,
    val nextBillingAt: String?,
) {
    companion object {
        fun from(preview: PlanChangePreviewResponse) =
            AdminBillingPlanChangePreviewGraphQlResponse(
                currentCycleMonths = preview.currentCycleMonths,
                newCycleMonths = preview.newCycleMonths,
                remainingDays = preview.remainingDays,
                remainingValue = preview.remainingValue.toString(),
                newAmount = preview.newAmount.toString(),
                creditUsed = preview.creditUsed.toString(),
                cardAmount = preview.cardAmount.toString(),
                creditAdded = preview.creditAdded.toString(),
                nextBillingAt = preview.nextBillingAt.asGraphQlValue(),
            )
    }
}

data class AdminBillingActionGraphQlResponse(
    val action: String,
    val resultStatus: String,
    val cardAmount: String?,
    val creditAdded: String?,
    val detail: AdminBillingSubscriptionDetailGraphQlResponse,
) {
    companion object {
        fun from(response: AdminBillingActionResponse) =
            AdminBillingActionGraphQlResponse(
                action = response.action,
                resultStatus = response.resultStatus,
                cardAmount = response.cardAmount?.toString(),
                creditAdded = response.creditAdded?.toString(),
                detail = AdminBillingSubscriptionDetailGraphQlResponse.from(response.detail),
            )
    }
}

data class AdminBillingPlanChangeGraphQlInput(
    val cycleMonths: Int,
    val expectedCardAmount: String,
    val expectedCreditAdded: String,
    val reason: String,
)
