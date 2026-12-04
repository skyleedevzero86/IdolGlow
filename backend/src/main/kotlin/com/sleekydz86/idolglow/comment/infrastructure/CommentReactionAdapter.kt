package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.application.dto.CommentReactionSummary
import com.sleekydz86.idolglow.comment.application.port.out.CommentReactionPort
import com.sleekydz86.idolglow.comment.domain.CommentDislike
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.like.application.port.out.ContentLikePort
import com.sleekydz86.idolglow.like.domain.ContentLike
import com.sleekydz86.idolglow.like.domain.LikeTarget
import com.sleekydz86.idolglow.like.domain.LikeTargetType
import org.springframework.stereotype.Component

@Component
class CommentReactionAdapter(
    private val contentLikePort: ContentLikePort,
    private val commentDislikeJpaRepository: CommentDislikeJpaRepository,
) : CommentReactionPort {
    override fun findReaction(
        userId: Long,
        commentId: Long,
    ): CommentReaction =
        when {
            contentLikePort.exists(userId, likeTarget(commentId)) -> CommentReaction.LIKE
            commentDislikeJpaRepository.existsByUserIdAndCommentId(userId, commentId) -> CommentReaction.DISLIKE
            else -> CommentReaction.NONE
        }

    override fun clear(
        userId: Long,
        commentId: Long,
    ) {
        contentLikePort.delete(userId, likeTarget(commentId))
        commentDislikeJpaRepository.deleteByUserIdAndCommentId(userId, commentId)
    }

    override fun save(
        userId: Long,
        commentId: Long,
        reaction: CommentReaction,
    ) {
        when (reaction) {
            CommentReaction.LIKE -> contentLikePort.save(ContentLike.of(userId, likeTarget(commentId)))
            CommentReaction.DISLIKE ->
                commentDislikeJpaRepository.save(CommentDislike(userId = userId, commentId = commentId))
            CommentReaction.NONE -> Unit
        }
    }

    override fun summarize(
        commentIds: Collection<Long>,
        viewerId: Long?,
    ): Map<Long, CommentReactionSummary> {
        val ids = commentIds.distinct()
        if (ids.isEmpty()) return emptyMap()
        val keys = ids.map(Long::toString)
        val likeCounts = contentLikePort.countByKeys(LikeTargetType.CONTENT_COMMENT, keys)
        val dislikeCounts =
            commentDislikeJpaRepository.countByCommentIds(ids).associate { (it[0] as Long) to (it[1] as Long) }
        val liked = viewerId?.let { contentLikePort.findLikedKeys(it, LikeTargetType.CONTENT_COMMENT, keys) }.orEmpty()
        val disliked = viewerId?.let { commentDislikeJpaRepository.findDislikedCommentIds(it, ids).toSet() }.orEmpty()
        return ids.associateWith { id ->
            CommentReactionSummary(
                likeCount = likeCounts[id.toString()] ?: 0L,
                dislikeCount = dislikeCounts[id] ?: 0L,
                myReaction = myReaction(id.toString() in liked, id in disliked),
            )
        }
    }

    private fun myReaction(
        liked: Boolean,
        disliked: Boolean,
    ): CommentReaction =
        when {
            liked -> CommentReaction.LIKE
            disliked -> CommentReaction.DISLIKE
            else -> CommentReaction.NONE
        }

    private fun likeTarget(commentId: Long): LikeTarget =
        LikeTarget(LikeTargetType.CONTENT_COMMENT, commentId.toString())
}
