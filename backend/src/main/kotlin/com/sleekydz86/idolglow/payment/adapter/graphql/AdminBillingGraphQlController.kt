package com.sleekydz86.idolglow.payment.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.payment.application.AdminBillingControlService
import com.sleekydz86.idolglow.payment.application.AdminBillingQueryService
import com.sleekydz86.idolglow.payment.application.AdminPlanChangeCommand
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingReceiptResponse
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class AdminBillingGraphQlController(
    private val queryService: AdminBillingQueryService,
    private val controlService: AdminBillingControlService,
) {
    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminBillingSubscriptions(
        @Argument status: TossBillingSubscriptionStatus?,
        @Argument keyword: String?,
        @Argument page: Int?,
        @Argument size: Int?,
    ): AdminBillingSubscriptionPageGraphQlResponse =
        AdminBillingSubscriptionPageGraphQlResponse.from(
            queryService.list(status, keyword, page ?: 0, size ?: DEFAULT_SIZE),
        )

    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminBillingSubscription(
        @Argument id: String,
    ): AdminBillingSubscriptionDetailGraphQlResponse =
        AdminBillingSubscriptionDetailGraphQlResponse.from(queryService.detail(id.toGraphQlIdLong("id")))

    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminBillingPlanChangePreview(
        @Argument subscriptionId: String,
        @Argument cycleMonths: Int,
    ): AdminBillingPlanChangePreviewGraphQlResponse =
        AdminBillingPlanChangePreviewGraphQlResponse.from(
            controlService.previewPlanChange(subscriptionId.toGraphQlIdLong("subscriptionId"), cycleMonths),
        )

    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminBillingChargeReceipt(
        @Argument subscriptionId: String,
        @Argument chargeId: String,
    ): AdminBillingReceiptResponse =
        queryService.receipt(subscriptionId.toGraphQlIdLong("subscriptionId"), chargeId.toGraphQlIdLong("chargeId"))

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminCancelBillingCharge(
        @Argument subscriptionId: String,
        @Argument chargeId: String,
        @Argument reason: String,
    ): AdminBillingActionGraphQlResponse =
        AdminBillingActionGraphQlResponse.from(
            controlService.cancelCharge(
                subscriptionId.toGraphQlIdLong("subscriptionId"),
                chargeId.toGraphQlIdLong("chargeId"),
                reason,
            ),
        )

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminScheduleBillingCancel(
        @Argument subscriptionId: String,
        @Argument reason: String,
    ): AdminBillingActionGraphQlResponse =
        AdminBillingActionGraphQlResponse.from(
            controlService.scheduleCancel(subscriptionId.toGraphQlIdLong("subscriptionId"), reason),
        )

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminWithdrawBillingCancel(
        @Argument subscriptionId: String,
        @Argument reason: String,
    ): AdminBillingActionGraphQlResponse =
        AdminBillingActionGraphQlResponse.from(
            controlService.withdrawCancel(subscriptionId.toGraphQlIdLong("subscriptionId"), reason),
        )

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminChangeBillingPlan(
        @Argument subscriptionId: String,
        @Argument input: AdminBillingPlanChangeGraphQlInput,
    ): AdminBillingActionGraphQlResponse =
        AdminBillingActionGraphQlResponse.from(
            controlService.changePlan(
                subscriptionId.toGraphQlIdLong("subscriptionId"),
                AdminPlanChangeCommand(
                    cycleMonths = input.cycleMonths,
                    expectedCardAmount = input.expectedCardAmount.toGraphQlIdLong("expectedCardAmount"),
                    expectedCreditAdded = input.expectedCreditAdded.toGraphQlIdLong("expectedCreditAdded"),
                    reason = input.reason,
                ),
            ),
        )

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminRetryBillingCharge(
        @Argument subscriptionId: String,
        @Argument chargeId: String,
        @Argument methodId: String,
        @Argument reason: String,
    ): AdminBillingActionGraphQlResponse =
        AdminBillingActionGraphQlResponse.from(
            controlService.retryCharge(
                subscriptionId.toGraphQlIdLong("subscriptionId"),
                chargeId.toGraphQlIdLong("chargeId"),
                methodId.toGraphQlIdLong("methodId"),
                reason,
            ),
        )

    private companion object {
        const val DEFAULT_SIZE = 20
    }
}
