package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CommentReactionResult
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReactionPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.like.LikeExceptionType
import com.sleekydz86.idolglow.like.application.dto.ContentLikeResult
import com.sleekydz86.idolglow.like.application.dto.LikeSummary
import com.sleekydz86.idolglow.like.application.port.out.DelegatedLikePort
import com.sleekydz86.idolglow.like.domain.LikeTargetType
import org.springframework.stereotype.Component

@Component
class CommentLikeDelegate(
    private val commentReactionUseCase: CommentReactionUseCase,
    private val commentReactionPort: CommentReactionPort,
    private val contentCommentPort: ContentCommentPort,
) : DelegatedLikePort {
    override val targetType: LikeTargetType = LikeTargetType.CONTENT_COMMENT

    override fun like(
        targetKey: String,
        userId: Long,
    ): ContentLikeResult =
        likeResultOf(existing { commentReactionUseCase.react(commentId(targetKey), userId, CommentReaction.LIKE) })

    override fun unlike(
        targetKey: String,
        userId: Long,
    ): ContentLikeResult = likeResultOf(existing { commentReactionUseCase.withdrawLike(commentId(targetKey), userId) })

    override fun summarize(
        targetKeys: Collection<String>,
        viewerId: Long?,
    ): Map<String, LikeSummary> {
        val commentIds = targetKeys.mapNotNull { it.toLongOrNull() }.distinct()
        if (commentIds.isEmpty()) return emptyMap()
        val owned =
            contentCommentPort
                .findAllByIds(commentIds)
                .filter { it.isOwnedBy(viewerId) }
                .map { it.id }
                .toSet()
        return commentReactionPort.summarize(commentIds, viewerId).entries.associate { (commentId, summary) ->
            commentId.toString() to
                LikeSummary(
                    likeCount = summary.likeCount,
                    liked = summary.myReaction == CommentReaction.LIKE,
                    likeable = commentId !in owned,
                )
        }
    }

    private fun likeResultOf(result: CommentReactionResult): ContentLikeResult =
        ContentLikeResult(liked = result.reaction == CommentReaction.LIKE.name, likeCount = result.likeCount)

    private fun existing(action: () -> CommentReactionResult): CommentReactionResult =
        try {
            action()
        } catch (exception: CustomException) {
            if (exception.getExceptionType() != ContentCommentExceptionType.COMMENT_NOT_FOUND) throw exception
            throw CustomException(LikeExceptionType.TARGET_NOT_FOUND).apply { initCause(exception) }
        }

    private fun commentId(targetKey: String): Long =
        targetKey.toLongOrNull() ?: throw CustomException(LikeExceptionType.TARGET_NOT_FOUND)
}
