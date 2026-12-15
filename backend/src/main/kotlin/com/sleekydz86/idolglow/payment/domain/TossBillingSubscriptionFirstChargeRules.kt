package com.sleekydz86.idolglow.payment.domain

fun TossBillingSubscription.awaitFirstCharge() {
    awaitingFirstCharge = true
}
