package com.sleekydz86.idolglow.comment.application.port.out

import com.sleekydz86.idolglow.comment.application.dto.CommentReactionSummary
import com.sleekydz86.idolglow.comment.domain.CommentReaction

interface CommentReactionPort {
    fun findReaction(
        userId: Long,
        commentId: Long,
    ): CommentReaction

    fun clear(
        userId: Long,
        commentId: Long,
    )

    fun save(
        userId: Long,
        commentId: Long,
        reaction: CommentReaction,
    )

    fun summarize(
        commentIds: Collection<Long>,
        viewerId: Long?,
    ): Map<Long, CommentReactionSummary>
}
