package com.sleekydz86.idolglow.payment.application.dto

import com.sleekydz86.idolglow.payment.domain.Payment

data class SaleCheckedPayment(
    val payment: Payment,
    val saleClosed: Boolean,
)
