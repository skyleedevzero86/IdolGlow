package com.sleekydz86.idolglow.comment.support

import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.glowcommunity.infrastructure.GlowCommunityPostJpaRepository
import org.springframework.context.ApplicationContext
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

data class CommentOutcome(
    val status: Int?,
    val failed: Boolean,
    val published: Int,
    val savedComments: Int,
    val notifications: Int,
    val notifySucceeded: Int,
    val notifyFailed: Int,
)

class CommentNotificationFailures(
    context: ApplicationContext,
) {
    private val client = CommentApiClient(context)
    private val comments = context.getBean(ContentCommentUseCase::class.java)
    private val posts = context.getBean(GlowCommunityPostJpaRepository::class.java)
    private val recorder = context.getBean(ConnectionHoldRecorder::class.java)
    private val outer = TransactionTemplate(context.getBean(PlatformTransactionManager::class.java))

    fun notificationInsertFails(): CommentOutcome {
        val owner = client.member()
        val writer = client.member()
        val target = client.token()
        val parentId = client.writeParent(owner, target)
        return observe(owner.id, REPLIES, parentId) {
            client.withCheck("notifications", "user_id <> ${owner.id}") {
                Result.success(client.reply(writer, target, parentId))
            }
        }
    }

    fun commentRollsBackAfterInsert(): CommentOutcome {
        val owner = client.member()
        val writer = client.member()
        val post = posts.save(GlowCommunityPost.create(owner.id, GlowCommunityTag.TALK, "되돌림 글", "본문"))
        val command = client.command(writer, ContentTargetType.GLOW_COMMUNITY_POST, post.id.toString(), null)
        return observe(owner.id, WRITTEN, writer.id) {
            client.withCheck("glow_community_posts", "user_id <> ${owner.id} or comment_count < 1") {
                runCatching { comments.create(command) }
                    .onFailure { if (!client.rejectedByCheck(it)) throw it }
                    .map { null }
            }
        }
    }

    fun insideOuterTransaction(rollback: Boolean): Pair<Int, CommentOutcome> {
        val owner = client.member()
        val writer = client.member()
        val target = client.token()
        val parentId = client.writeParent(owner, target)
        var beforeOuterEnds = -1
        val outcome =
            observe(owner.id, REPLIES, parentId) {
                val succeededBefore = client.notified("success")
                outer.executeWithoutResult { status ->
                    comments.create(client.command(writer, ContentTargetType.PRODUCT, target, parentId))
                    beforeOuterEnds = client.notified("success") - succeededBefore
                    if (rollback) status.setRollbackOnly()
                }
                Result.success(null)
            }
        return beforeOuterEnds to outcome
    }

    private fun observe(
        ownerId: Long,
        countSql: String,
        countId: Long,
        action: () -> Result<Int?>,
    ): CommentOutcome {
        val succeededBefore = client.notified("success")
        val failedBefore = client.notified("failure")
        recorder.reset()
        val result = action()
        return CommentOutcome(
            status = result.getOrNull(),
            failed = result.isFailure,
            published = recorder.publishes.size,
            savedComments = client.query(countSql, countId),
            notifications = client.notifications(ownerId),
            notifySucceeded = client.notified("success") - succeededBefore,
            notifyFailed = client.notified("failure") - failedBefore,
        )
    }

    private companion object {
        const val REPLIES = "select count(*) from content_comments where parent_id = ?"
        const val WRITTEN = "select count(*) from content_comments where user_id = ?"
    }
}
