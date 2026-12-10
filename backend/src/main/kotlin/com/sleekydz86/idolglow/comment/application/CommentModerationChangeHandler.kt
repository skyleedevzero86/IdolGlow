package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.ops.ContentModerationExceptionType
import com.sleekydz86.idolglow.ops.application.ContentModerationRules
import com.sleekydz86.idolglow.ops.application.ModerationAction
import com.sleekydz86.idolglow.ops.application.port.OpsChangeHandler
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class CommentModerationChangeHandler(
    private val contentCommentPort: ContentCommentPort,
    private val rules: ContentModerationRules,
) : OpsChangeHandler {
    override val type: String = TYPE

    override fun canonicalTarget(target: String): String = rules.targetId(target).toString()

    override fun auditNote(payload: String): String = rules.auditNoteOf(payload)

    override fun lockTarget(target: String) {
        lockedComment(target)
    }

    override fun validate(
        target: String,
        payload: String,
    ) {
        val comment = activeComment(target)
        rules.validateProposal(type, target, payload, comment.blinded)
    }

    override fun snapshot(target: String): String =
        activeComment(target).let { comment ->
            rules.snapshotOf(comment.blinded, null, comment.blindedAt)
        }

    override fun apply(
        target: String,
        payload: String,
    ) {
        val comment = activeComment(target)
        when (rules.applicableOrder(payload, comment.blinded).action) {
            ModerationAction.BLIND -> comment.blind(LocalDateTime.now())
            ModerationAction.UNBLIND -> comment.unblind()
        }
        contentCommentPort.save(comment)
    }

    override fun revert(
        target: String,
        beforeSnapshot: String,
    ) {
        val comment = lockedComment(target)?.takeUnless { it.isDeleted() }
        val snapshot = rules.revertibleSnapshot(beforeSnapshot, comment?.blinded)
        val restored = requireNotNull(comment)
        if (snapshot.blinded) restored.blind(snapshot.blindedAt ?: LocalDateTime.now()) else restored.unblind()
        contentCommentPort.save(restored)
    }

    private fun activeComment(target: String): ContentComment =
        lockedComment(target)?.takeUnless { it.isDeleted() }
            ?: throw CustomException(ContentModerationExceptionType.TARGET_NOT_FOUND)

    private fun lockedComment(target: String): ContentComment? =
        rules
            .targetId(target)
            .let { contentCommentPort.findByIdForUpdate(it) }

    companion object {
        const val TYPE: String = "CONTENT_COMMENT_MODERATION"
    }
}
