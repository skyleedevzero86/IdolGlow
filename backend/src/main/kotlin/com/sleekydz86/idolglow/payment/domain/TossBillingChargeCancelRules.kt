package com.sleekydz86.idolglow.payment.domain

import java.time.LocalDateTime

fun TossBillingCharge.isCanceling(): Boolean = status == TossBillingChargeStatus.CANCELING

fun TossBillingCharge.isRetryable(): Boolean = status == TossBillingChargeStatus.FAILED

fun TossBillingCharge.isCancelable(now: LocalDateTime): Boolean = hasCancelableStatus() && isWithinCancelWindow(now)

internal fun TossBillingCharge.hasCancelableStatus(): Boolean =
    status == TossBillingChargeStatus.DONE && paymentKey != null

internal fun TossBillingCharge.isWithinCancelWindow(now: LocalDateTime): Boolean {
    val deadline = cancelDeadline() ?: return false
    return !now.isAfter(deadline)
}
