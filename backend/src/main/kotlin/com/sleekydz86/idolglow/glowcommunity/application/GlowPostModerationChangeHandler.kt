package com.sleekydz86.idolglow.glowcommunity.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.ops.ContentModerationExceptionType
import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowCommunityPostPort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.ops.application.ContentModerationRules
import com.sleekydz86.idolglow.ops.application.ModerationAction
import com.sleekydz86.idolglow.ops.application.port.OpsChangeHandler
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class GlowPostModerationChangeHandler(
    private val glowCommunityPostPort: GlowCommunityPostPort,
    private val rules: ContentModerationRules,
) : OpsChangeHandler {
    override val type: String = TYPE

    override fun canonicalTarget(target: String): String = rules.targetId(target).toString()

    override fun auditNote(payload: String): String = rules.auditNoteOf(payload)

    override fun lockTarget(target: String) {
        lockedPost(target)
    }

    override fun validate(
        target: String,
        payload: String,
    ) {
        val post = activePost(target)
        rules.validateProposal(type, target, payload, post.blinded)
    }

    override fun snapshot(target: String): String {
        val post = activePost(target)
        return rules.snapshotOf(post.blinded, post.blindReason, post.blindedAt)
    }

    override fun apply(
        target: String,
        payload: String,
    ) {
        val post = activePost(target)
        when (rules.applicableOrder(payload, post.blinded).action) {
            ModerationAction.BLIND -> post.blind(LocalDateTime.now(), GlowCommunityPost.ADMIN_BLIND_REASON)
            ModerationAction.UNBLIND -> post.unblind()
        }
        glowCommunityPostPort.save(post)
    }

    override fun revert(
        target: String,
        beforeSnapshot: String,
    ) {
        val post = lockedPost(target)
        val snapshot = rules.revertibleSnapshot(beforeSnapshot, post?.blinded)
        val restored = requireNotNull(post)
        if (snapshot.blinded) {
            restored.blind(snapshot.blindedAt ?: LocalDateTime.now(), snapshot.blindReason.orEmpty())
        } else {
            restored.unblind()
        }
        glowCommunityPostPort.save(restored)
    }

    private fun activePost(target: String): GlowCommunityPost =
        lockedPost(target) ?: throw CustomException(ContentModerationExceptionType.TARGET_NOT_FOUND)

    private fun lockedPost(target: String): GlowCommunityPost? =
        rules
            .targetId(target)
            .let { glowCommunityPostPort.findActiveByIdForUpdate(it) }

    companion object {
        const val TYPE: String = "GLOW_POST_MODERATION"
    }
}
