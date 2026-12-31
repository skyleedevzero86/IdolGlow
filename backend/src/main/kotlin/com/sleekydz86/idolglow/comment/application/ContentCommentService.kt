package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentResult
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.dto.MyReviewResult
import com.sleekydz86.idolglow.comment.application.event.ContentCommentCreatedEvent
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReactionPort
import com.sleekydz86.idolglow.comment.application.port.out.CommentTargetPolicy
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentAuthorPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import com.sleekydz86.idolglow.global.support.ContentTargetPath
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime

@Service
@Transactional
class ContentCommentService(
    private val contentCommentPort: ContentCommentPort,
    private val contentCommentAuthorPort: ContentCommentAuthorPort,
    private val applicationEventPublisher: ApplicationEventPublisher,
    targetPolicies: List<CommentTargetPolicy>,
    private val commentReactionPort: CommentReactionPort,
    transactionManager: PlatformTransactionManager,
) : ContentCommentUseCase {
    private val transactionTemplate = TransactionTemplate(transactionManager)
    private val policies: Map<ContentTargetType, CommentTargetPolicy> = targetPolicies.associateBy { it.targetType }

    @Transactional(readOnly = true)
    override fun findComments(
        target: ContentCommentTarget,
        viewer: ContentCommentViewer,
        request: OffsetPageRequest,
        latestFirst: Boolean,
    ): OffsetPageResult<ContentCommentResult> {
        val normalizedTarget = target.copy(key = normalizeKey(target.key))
        policies[normalizedTarget.type]?.checkReadable(normalizedTarget.key, viewer.userId, viewer.admin)
        val normalized = OffsetPageRequest.of(request.page, request.size)
        val roots = contentCommentPort.findThreadRoots(normalizedTarget, normalized, latestFirst)
        val replies =
            roots.items
                .takeIf { it.isNotEmpty() }
                ?.let { items -> contentCommentPort.findRepliesByRootIds(items.map { it.id }) }
                .orEmpty()
        val assembler = assemblerFor(roots.items + replies, viewer, withReactions = true)
        return OffsetPageResult.of(assembler.assemble(roots.items, replies), normalized, roots.totalElements)
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    override fun create(command: CreateContentCommentCommand): ContentCommentResult {
        val (created, event) =
            transactionTemplate.execute {
                val key = normalizeKey(command.targetKey)
                val path = ContentTargetPath.normalize(command.targetPath)
                val title =
                    command.targetTitle
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.take(ContentComment.TARGET_TITLE_MAX_LENGTH)
                        ?: (path ?: key).take(ContentComment.TARGET_TITLE_MAX_LENGTH)
                val policy = policies[command.targetType]
                policy?.checkWritable(key, command.userId)
                val parent = command.parentId?.let { loadParent(it, command.targetType, key) }
                val content = command.contentMarkdown
                val comment =
                    parent?.reply(command.userId, title, path, content)
                        ?: ContentComment.create(command.userId, command.targetType, key, title, path, content)
                val saved = contentCommentPort.save(comment)
                policy?.commentAdded(key)
                assemblerFor(listOf(saved), ContentCommentViewer(command.userId)).toResult(saved) to
                    ContentCommentCreatedEvent(
                        commentId = saved.id,
                        actorUserId = command.userId,
                        targetType = command.targetType,
                        targetKey = key,
                        targetTitle = title,
                        targetPath = saved.targetPath,
                        parentAuthorId = parent?.userId,
                    )
            } ?: error("댓글 저장 결과를 받지 못했습니다.")
        applicationEventPublisher.publishEvent(event)
        return created
    }

    override fun update(
        commentId: Long,
        userId: Long,
        contentMarkdown: String,
    ): ContentCommentResult {
        val comment = loadActive(commentId)
        if (!comment.isOwnedBy(userId)) throw CustomException(ContentCommentExceptionType.NOT_COMMENT_OWNER)
        comment.edit(contentMarkdown)
        val saved = contentCommentPort.save(comment)
        return assemblerFor(listOf(saved), ContentCommentViewer(userId), withReactions = true).toResult(saved)
    }

    override fun delete(
        commentId: Long,
        viewer: ContentCommentViewer,
    ) {
        val comment = loadActive(commentId)
        if (!comment.isOwnedBy(viewer.userId) && !viewer.admin) {
            throw CustomException(ContentCommentExceptionType.NOT_COMMENT_OWNER)
        }
        val counted = contentCommentPort.findById(commentId, includeWithdrawnAuthor = false) != null
        comment.delete(LocalDateTime.now())
        contentCommentPort.save(comment)
        if (counted) policies[comment.targetType]?.commentRemoved(comment.targetKey)
    }

    @Transactional(readOnly = true)
    override fun findMyReviews(
        userId: Long,
        request: OffsetPageRequest,
    ): OffsetPageResult<MyReviewResult> {
        val normalized = OffsetPageRequest.of(request.page, request.size)
        val slice = contentCommentPort.findActiveByUserId(userId, normalized)
        val parentIds = slice.items.mapNotNull { it.parentId }.toSet()
        val parents =
            contentCommentPort
                .findAllByIds(parentIds, includeWithdrawnAuthor = false)
                .associateBy { it.id }
        val items =
            slice.items.map { comment ->
                MyReviewResult(
                    commentId = comment.id,
                    targetType = comment.targetType.name,
                    targetKey = comment.targetKey,
                    targetTitle = comment.targetTitle,
                    targetPath = comment.targetPath,
                    contentMarkdown = comment.contentMarkdown,
                    excerpt = MarkdownExcerpt.of(comment.contentMarkdown),
                    parentId = comment.parentId,
                    parentExcerpt = comment.parentId?.let { parentExcerptOf(parents[it], userId) },
                    parentBlinded = comment.parentId?.let { parents[it] }?.isBlindedFor(userId) ?: false,
                    parentDeleted = comment.parentId?.let { parents[it]?.isDeleted() ?: true } ?: false,
                    depth = comment.depth,
                    createdAt = comment.createdAt,
                    updatedAt = comment.updatedAt,
                )
            }
        return OffsetPageResult.of(items, normalized, slice.totalElements)
    }

    private fun parentExcerptOf(
        parent: ContentComment?,
        viewerId: Long,
    ): String =
        when {
            parent == null || parent.isDeleted() -> ContentCommentTreeAssembler.DELETED_PLACEHOLDER
            parent.isBlindedFor(viewerId) -> ContentCommentTreeAssembler.BLINDED_PLACEHOLDER
            else -> MarkdownExcerpt.of(parent.contentMarkdown)
        }

    private fun ContentComment.isBlindedFor(viewerId: Long): Boolean =
        !isDeleted() && !isContentVisibleTo(viewerId, admin = false)

    private fun loadParent(
        parentId: Long,
        targetType: ContentTargetType,
        targetKey: String,
    ): ContentComment {
        val parent =
            contentCommentPort.findById(parentId, includeWithdrawnAuthor = false)
                ?: throw IllegalArgumentException("답글을 달 댓글을 찾을 수 없습니다.")
        require(parent.belongsTo(targetType, targetKey)) { "다른 콘텐츠의 댓글에는 답글을 달 수 없습니다." }
        return parent
    }

    private fun loadActive(commentId: Long): ContentComment =
        contentCommentPort.findById(commentId)?.takeUnless { it.isDeleted() }
            ?: throw CustomException(ContentCommentExceptionType.COMMENT_NOT_FOUND)

    private fun assemblerFor(
        comments: List<ContentComment>,
        viewer: ContentCommentViewer,
        withReactions: Boolean = false,
    ): ContentCommentTreeAssembler {
        val active = comments.filterNot { it.isDeleted() }
        val userIds = active.map { it.userId }.toSet()
        val nicknames = if (userIds.isEmpty()) emptyMap() else contentCommentAuthorPort.findNicknames(userIds)
        val reactions =
            if (withReactions) commentReactionPort.summarize(active.map { it.id }, viewer.userId) else emptyMap()
        return ContentCommentTreeAssembler(nicknames, viewer, reactions)
    }

    private fun normalizeKey(raw: String): String {
        val key = raw.trim()
        require(key.isNotEmpty()) { "대상 키를 입력해 주세요." }
        require(key.length <= ContentComment.TARGET_KEY_MAX_LENGTH) {
            "대상 키는 ${ContentComment.TARGET_KEY_MAX_LENGTH}자 이하여야 합니다."
        }
        return key
    }
}
