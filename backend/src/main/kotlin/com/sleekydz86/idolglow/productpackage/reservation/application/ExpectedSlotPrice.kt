package com.sleekydz86.idolglow.productpackage.reservation.application

import java.math.BigDecimal

data class ExpectedSlotPrice(
    val totalPrice: BigDecimal,
    val memberPrice: BigDecimal,
    val membershipApplied: Boolean,
)
