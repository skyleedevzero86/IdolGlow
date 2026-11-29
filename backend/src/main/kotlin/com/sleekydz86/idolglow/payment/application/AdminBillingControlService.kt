package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.AdminBillingExceptionType
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingActionResponse
import com.sleekydz86.idolglow.payment.application.dto.PlanChangePreviewResponse
import com.sleekydz86.idolglow.payment.application.dto.RetryTossBillingChargeRequest
import com.sleekydz86.idolglow.payment.domain.BillingCancelPendingException
import com.sleekydz86.idolglow.payment.domain.BillingChargeNotCancelableException
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import java.time.LocalDateTime

data class AdminPlanChangeCommand(
    val cycleMonths: Int,
    val expectedCardAmount: Long,
    val expectedCreditAdded: Long,
    val reason: String?,
)

@Service
class AdminBillingControlService(
    private val txService: AdminBillingControlTxService,
    private val chargeCancelService: BillingChargeCancelService,
    private val tossBillingService: TossBillingService,
    private val planChangeService: BillingPlanChangeService,
    private val adminAuditService: AdminAuditService,
    private val queryService: AdminBillingQueryService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun cancelCharge(
        subscriptionId: Long,
        chargeId: Long,
        reason: String?,
        now: LocalDateTime = LocalDateTime.now(),
    ): AdminBillingActionResponse {
        val normalized = AdminBillingReason.normalize(reason)
        val target = txService.forChargeCancel(subscriptionId, chargeId, now)
        val result =
            try {
                chargeCancelService.cancel(target.userId, chargeId, normalized, now)
            } catch (error: BillingChargeNotCancelableException) {
                log.warn("관리자 회차 취소 상태 충돌 subscriptionId={} chargeId={}", subscriptionId, chargeId, error)
                throw CustomException(AdminBillingExceptionType.STATE_CONFLICT)
            } catch (error: BillingCancelPendingException) {
                audit(
                    ACTION_CHARGE_CANCEL_REQUESTED,
                    subscriptionId,
                    "chargeId=$chargeId status=${TossBillingChargeStatus.CANCELING} reason=$normalized",
                )
                throw error
            }
        audit(ACTION_CHARGE_CANCEL, subscriptionId, "chargeId=$chargeId status=${result.status} reason=$normalized")
        return respond(ACTION_CHARGE_CANCEL, result.status.name, subscriptionId)
    }

    fun scheduleCancel(
        subscriptionId: Long,
        reason: String?,
    ): AdminBillingActionResponse {
        val normalized = AdminBillingReason.normalize(reason)
        val target = txService.forScheduleCancel(subscriptionId)
        val result = tossBillingService.cancelSubscription(target.userId)
        audit(ACTION_SUBSCRIPTION_CANCEL, subscriptionId, "status=${result.status} reason=$normalized")
        return respond(ACTION_SUBSCRIPTION_CANCEL, result.status.name, subscriptionId)
    }

    fun withdrawCancel(
        subscriptionId: Long,
        reason: String?,
        now: LocalDateTime = LocalDateTime.now(),
    ): AdminBillingActionResponse {
        val normalized = AdminBillingReason.normalize(reason)
        val target = txService.forWithdrawCancel(subscriptionId, now)
        val result = tossBillingService.withdrawCancelSubscription(target.userId)
        audit(ACTION_SUBSCRIPTION_WITHDRAW, subscriptionId, "status=${result.status} reason=$normalized")
        return respond(ACTION_SUBSCRIPTION_WITHDRAW, result.status.name, subscriptionId)
    }

    fun previewPlanChange(
        subscriptionId: Long,
        cycleMonths: Int,
    ): PlanChangePreviewResponse =
        planChangeService.preview(txService.forPlanChange(subscriptionId).userId, cycleMonths)

    fun changePlan(
        subscriptionId: Long,
        command: AdminPlanChangeCommand,
    ): AdminBillingActionResponse {
        val normalized = AdminBillingReason.normalize(command.reason)
        val target = txService.forPlanChange(subscriptionId)
        val result =
            planChangeService.change(
                target.userId,
                PlanChangeCommand(command.cycleMonths, command.expectedCardAmount, command.expectedCreditAdded),
            )
        audit(
            ACTION_PLAN_CHANGE,
            subscriptionId,
            "toCycleMonths=${command.cycleMonths} status=${result.status} cardAmount=${result.cardAmount} " +
                "creditAdded=${result.creditAdded} reason=$normalized",
        )
        return respond(ACTION_PLAN_CHANGE, result.status.name, subscriptionId)
            .copy(cardAmount = result.cardAmount, creditAdded = result.creditAdded)
    }

    fun retryCharge(
        subscriptionId: Long,
        chargeId: Long,
        methodId: Long,
        reason: String?,
    ): AdminBillingActionResponse {
        val normalized = AdminBillingReason.normalize(reason)
        val target = txService.forChargeRetry(subscriptionId, chargeId, methodId)
        val result =
            tossBillingService.retryFailedCharge(target.userId, chargeId, RetryTossBillingChargeRequest(methodId))
        audit(
            ACTION_CHARGE_RETRY,
            subscriptionId,
            "chargeId=$chargeId methodId=$methodId status=${result.status} reason=$normalized",
        )
        return respond(ACTION_CHARGE_RETRY, result.status.name, subscriptionId)
    }

    private fun respond(
        action: String,
        resultStatus: String,
        subscriptionId: Long,
    ): AdminBillingActionResponse =
        AdminBillingActionResponse(action, resultStatus, detail = queryService.detail(subscriptionId))

    private fun audit(
        actionCode: String,
        subscriptionId: Long,
        detail: String,
    ) {
        try {
            adminAuditService.log(actionCode, TARGET_TYPE, subscriptionId, detail)
        } catch (error: DataAccessException) {
            log.error("관리자 빌링 행동 기록 저장 실패 action={} subscriptionId={}", actionCode, subscriptionId, error)
        }
    }

    companion object {
        const val TARGET_TYPE = "BILLING_SUBSCRIPTION"
        const val ACTION_CHARGE_CANCEL = "BILLING_CHARGE_CANCEL"
        const val ACTION_CHARGE_CANCEL_REQUESTED = "BILLING_CHARGE_CANCEL_REQUESTED"
        const val ACTION_SUBSCRIPTION_CANCEL = "BILLING_SUBSCRIPTION_CANCEL"
        const val ACTION_SUBSCRIPTION_WITHDRAW = "BILLING_SUBSCRIPTION_WITHDRAW"
        const val ACTION_PLAN_CHANGE = "BILLING_PLAN_CHANGE"
        const val ACTION_CHARGE_RETRY = "BILLING_CHARGE_RETRY"
    }
}
