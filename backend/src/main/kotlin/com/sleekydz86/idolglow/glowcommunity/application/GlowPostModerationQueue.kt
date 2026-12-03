package com.sleekydz86.idolglow.glowcommunity.application

import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowCommunityReactionPort
import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowPostModerationQueuePort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.ops.application.ReportCounts
import com.sleekydz86.idolglow.ops.application.ReportedContentQueue
import com.sleekydz86.idolglow.ops.application.ReportedContentView
import org.springframework.stereotype.Component

@Component
class GlowPostModerationQueue(
    private val glowPostModerationQueuePort: GlowPostModerationQueuePort,
    private val glowCommunityReactionPort: GlowCommunityReactionPort,
) : ReportedContentQueue {
    override val type: String = GlowPostModerationChangeHandler.TYPE

    override fun reported(limit: Int): List<ReportedContentView> {
        val posts = glowPostModerationQueuePort.findModerationQueue(limit)
        val reasons =
            glowCommunityReactionPort
                .findReportsByPostIds(posts.map { it.id })
                .groupBy({ it.postId }, { it.reason })
        return posts.map { post ->
            ReportedContentView.of(
                targetType = TARGET_TYPE,
                targetId = post.id,
                title = post.title,
                body = post.contentMarkdown,
                counts =
                    ReportCounts(
                        reportCount = post.reportCount,
                        reasons = reasons[post.id].orEmpty().filterNotNull(),
                        blinded = post.blinded,
                        autoBlinded = post.blinded && post.blindReason == GlowCommunityPost.AUTO_BLIND_REASON,
                        lastReportedAt = post.lastReportedAt,
                    ),
            )
        }
    }

    companion object {
        const val TARGET_TYPE: String = "POST"
    }
}
