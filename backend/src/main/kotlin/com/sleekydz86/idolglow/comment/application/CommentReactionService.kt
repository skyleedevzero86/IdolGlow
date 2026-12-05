package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CommentReactionResult
import com.sleekydz86.idolglow.comment.application.dto.CommentReactionSummary
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReactionPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class CommentReactionService(
    private val contentCommentPort: ContentCommentPort,
    private val commentReactionPort: CommentReactionPort,
) : CommentReactionUseCase {
    override fun react(
        commentId: Long,
        userId: Long,
        reaction: CommentReaction,
    ): CommentReactionResult {
        val comment = lockActiveComment(contentCommentPort, commentId)
        if (comment.isOwnedBy(userId)) throw CustomException(ContentCommentExceptionType.SELF_REACTION)
        if (commentReactionPort.findReaction(userId, commentId) != reaction) {
            commentReactionPort.clear(userId, commentId)
            commentReactionPort.save(userId, commentId, reaction)
        }
        return resultOf(commentId, userId)
    }

    override fun withdrawLike(
        commentId: Long,
        userId: Long,
    ): CommentReactionResult {
        lockActiveComment(contentCommentPort, commentId)
        if (commentReactionPort.findReaction(userId, commentId) == CommentReaction.LIKE) {
            commentReactionPort.clear(userId, commentId)
        }
        return resultOf(commentId, userId)
    }

    private fun resultOf(
        commentId: Long,
        userId: Long,
    ): CommentReactionResult {
        val summary =
            commentReactionPort.summarize(listOf(commentId), userId)[commentId] ?: CommentReactionSummary.EMPTY
        return CommentReactionResult(
            commentId = commentId,
            reaction = summary.myReaction.name,
            likeCount = summary.likeCount,
            dislikeCount = summary.dislikeCount,
        )
    }
}

internal fun lockActiveComment(
    contentCommentPort: ContentCommentPort,
    commentId: Long,
): ContentComment =
    contentCommentPort
        .findByIdForUpdate(commentId, includeWithdrawnAuthor = false)
        ?.takeUnless { it.isDeleted() }
        ?: throw CustomException(ContentCommentExceptionType.COMMENT_NOT_FOUND)
