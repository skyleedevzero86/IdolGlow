package com.sleekydz86.idolglow.payment.domain

import java.time.LocalDateTime

fun TossBillingSubscription.canScheduleCancel(): Boolean =
    status == TossBillingSubscriptionStatus.ACTIVE || status == TossBillingSubscriptionStatus.PAUSED

fun TossBillingSubscription.canWithdrawCancel(now: LocalDateTime): Boolean {
    val end = endsAt
    return status == TossBillingSubscriptionStatus.CANCEL_SCHEDULED && (end == null || !now.isAfter(end))
}

fun TossBillingSubscription.pauseForBlockedAccount(): Boolean {
    if (status != TossBillingSubscriptionStatus.ACTIVE) return false
    status = TossBillingSubscriptionStatus.PAUSED
    retryAt = null
    return true
}
