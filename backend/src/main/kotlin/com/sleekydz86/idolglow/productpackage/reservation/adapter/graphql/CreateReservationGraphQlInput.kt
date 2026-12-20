package com.sleekydz86.idolglow.productpackage.reservation.adapter.graphql

data class CreateReservationGraphQlInput(
    val reservationSlotId: String,
    val totalPrice: String,
    val quantity: Int? = null,
    val userCouponId: String? = null,
)
