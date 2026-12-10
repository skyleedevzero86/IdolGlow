package com.sleekydz86.idolglow.payment.domain

interface BlockedAccountBilling {
    fun pauseAutoRenewal(userId: Long): Boolean
}
