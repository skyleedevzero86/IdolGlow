package com.sleekydz86.idolglow.glowfeed.application.port.`in`

import com.sleekydz86.idolglow.glowfeed.application.dto.MyLikedItemResult

interface MyLikesQueryUseCase {
    fun findMyLikes(userId: Long): List<MyLikedItemResult>
}
