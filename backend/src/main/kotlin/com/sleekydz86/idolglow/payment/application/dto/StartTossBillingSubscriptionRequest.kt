package com.sleekydz86.idolglow.payment.application.dto

import com.sleekydz86.idolglow.payment.application.BillingDefaults
import com.sleekydz86.idolglow.payment.domain.BillingCycle
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class StartTossBillingSubscriptionRequest(
    @field:NotBlank
    @field:Size(max = 200)
    val orderName: String = BillingDefaults.DEFAULT_ORDER_NAME,
    val chargeImmediately: Boolean = true,
    val cycleMonths: Int = BillingCycle.MONTHLY.months,
    val autoRenew: Boolean = true,
    @field:Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    val requestId: String? = null,
)
