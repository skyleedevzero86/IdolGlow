package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CommentReactionSummary
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentResult
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.domain.ContentComment

class ContentCommentTreeAssembler(
    private val nicknames: Map<Long, String>,
    private val viewer: ContentCommentViewer,
    private val reactions: Map<Long, CommentReactionSummary> = emptyMap(),
) {
    fun assemble(
        roots: List<ContentComment>,
        replies: List<ContentComment>,
    ): List<ContentCommentResult> {
        val childrenByParentId = replies.groupBy { it.parentId }
        return roots.mapNotNull { build(it, childrenByParentId) }
    }

    fun toResult(
        comment: ContentComment,
        replies: List<ContentCommentResult> = emptyList(),
    ): ContentCommentResult =
        if (comment.isDeleted()) {
            ContentCommentResult(
                id = comment.id,
                targetType = comment.targetType.name,
                targetKey = comment.targetKey,
                parentId = comment.parentId,
                depth = comment.depth,
                contentMarkdown = DELETED_PLACEHOLDER,
                authorName = null,
                authorId = null,
                createdAt = comment.createdAt,
                updatedAt = null,
                mine = false,
                deleted = true,
                replies = replies,
            )
        } else {
            activeResult(comment, replies)
        }

    private fun activeResult(
        comment: ContentComment,
        replies: List<ContentCommentResult>,
    ): ContentCommentResult {
        val reaction = reactions[comment.id] ?: CommentReactionSummary.EMPTY
        val visible = comment.isContentVisibleTo(viewer.userId, viewer.admin)
        return ContentCommentResult(
            id = comment.id,
            targetType = comment.targetType.name,
            targetKey = comment.targetKey,
            parentId = comment.parentId,
            depth = comment.depth,
            contentMarkdown = if (visible) comment.contentMarkdown else "",
            authorName = nicknames[comment.userId] ?: UNKNOWN_AUTHOR,
            authorId = comment.userId,
            createdAt = comment.createdAt,
            updatedAt = comment.updatedAt,
            mine = comment.isOwnedBy(viewer.userId),
            deleted = false,
            replies = replies,
            likeCount = reaction.likeCount,
            dislikeCount = reaction.dislikeCount,
            myReaction = reaction.myReaction.name,
            blinded = comment.blinded,
        )
    }

    private fun build(
        comment: ContentComment,
        childrenByParentId: Map<Long?, List<ContentComment>>,
    ): ContentCommentResult? {
        val replies =
            childrenByParentId[comment.id]
                .orEmpty()
                .sortedWith(compareBy<ContentComment>({ it.createdAt }, { it.id }))
                .mapNotNull { build(it, childrenByParentId) }
        if (comment.isDeleted() && replies.isEmpty()) return null
        return toResult(comment, replies)
    }

    companion object {
        const val DELETED_PLACEHOLDER = "삭제된 댓글입니다"
        const val BLINDED_PLACEHOLDER = "신고로 가려진 댓글입니다"
        const val UNKNOWN_AUTHOR = "알 수 없음"
    }
}
