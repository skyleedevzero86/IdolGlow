package com.sleekydz86.idolglow.glowcommunity.domain

interface CommunityCommentCounter {
    fun recountCommentsOfAuthor(userId: Long)
}
