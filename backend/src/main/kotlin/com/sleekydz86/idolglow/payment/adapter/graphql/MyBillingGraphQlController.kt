package com.sleekydz86.idolglow.payment.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.payment.application.BillingMemberReceiptService
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingReceiptResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class MyBillingGraphQlController(
    private val billingMemberReceiptService: BillingMemberReceiptService,
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
) {
    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    fun myBillingChargeReceipt(
        @Argument chargeId: String,
    ): AdminBillingReceiptResponse =
        billingMemberReceiptService.receipt(
            authenticatedUserIdResolver.resolveRequired(),
            chargeId.toGraphQlIdLong("chargeId"),
        )
}
