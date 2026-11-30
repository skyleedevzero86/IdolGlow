package com.sleekydz86.idolglow.comment.domain

import java.util.Locale

enum class CommentReaction {
    LIKE,
    DISLIKE,
    NONE,
    ;

    companion object {
        fun parse(raw: String?): CommentReaction {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.name == normalized }
                ?: throw IllegalArgumentException("평가는 LIKE, DISLIKE, NONE 중 하나여야 합니다.")
        }
    }
}
