package com.sleekydz86.idolglow.payment.domain

class BillingChargeNotCancelableException(
    message: String,
) : IllegalArgumentException(message)
