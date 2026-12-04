package com.sleekydz86.idolglow.wish.application.dto

data class EventInfoWishCommand(
    val source: String,
    val contentId: String,
    val title: String?,
    val imageUrl: String?,
    val startDate: String?,
    val endDate: String?,
)
