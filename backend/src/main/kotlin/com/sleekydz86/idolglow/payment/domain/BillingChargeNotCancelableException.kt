package com.sleekydz86.idolglow.payment.domain

class BillingChargeNotCancelableException(
    message: String,
    val block: BillingChargeCancelBlock,
) : IllegalArgumentException(message)
