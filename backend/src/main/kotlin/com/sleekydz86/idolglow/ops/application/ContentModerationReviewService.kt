package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.ops.application.port.OpsChangeRequestPort
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ContentModerationReviewService(
    private val queues: List<ReportedContentQueue>,
    private val opsChangeRequestPort: OpsChangeRequestPort,
    private val opsChangeCommandService: OpsChangeCommandService,
    private val rules: ContentModerationRules,
    @Value("\${app.mcp.content-moderation.agent-name:content-moderation-agent}")
    private val agentName: String,
) {
    @Transactional(readOnly = true)
    fun listReported(): List<ReportedContentView> {
        requireAdmin()
        return queues
            .flatMap { queue -> withOpenRequests(queue.type, queue.reported(ReportedContentView.QUEUE_LIMIT)) }
            .sortedWith(ReportedContentView.QUEUE_ORDER)
            .take(ReportedContentView.QUEUE_LIMIT)
    }

    fun propose(
        targetType: String,
        targetId: Long,
        action: String,
        reason: String?,
    ): ContentModerationProposalView {
        requireAdmin()
        val payload = rules.payloadOf(ModerationAction.parse(action), reason)
        val saved =
            opsChangeCommandService.request(
                OpsChangeCommand(
                    type = changeTypeOf(targetType),
                    target = targetId.toString(),
                    payload = payload,
                    kind = OpsActorKind.AGENT,
                    agentName = agentName,
                ),
            )
        return ContentModerationProposalView(requestId = saved.id, status = saved.status.name)
    }

    private fun withOpenRequests(
        type: String,
        views: List<ReportedContentView>,
    ): List<ReportedContentView> {
        val openByTarget =
            opsChangeRequestPort
                .findOpen(type, views.map { it.targetId.toString() })
                .associate { it.target to it.id }
        return views.map { it.copy(openRequestId = openByTarget[it.targetId.toString()]) }
    }

    private fun changeTypeOf(targetType: String): String =
        TARGET_TYPES[targetType.trim().uppercase()]
            ?: throw IllegalArgumentException("처리 대상 종류는 COMMENT 또는 POST 만 받습니다. targetType=$targetType")

    private fun requireAdmin() {
        val roles =
            SecurityContextHolder
                .getContext()
                .authentication
                ?.authorities
                ?.mapNotNull { it.authority?.removePrefix("ROLE_") }
                .orEmpty()
        if (UserRole.ADMIN.name !in roles) {
            throw IllegalArgumentException("신고 콘텐츠 처리 권한이 없습니다. role=${roles.joinToString(",")}")
        }
    }

    companion object {
        private val TARGET_TYPES: Map<String, String> =
            mapOf(
                "COMMENT" to "CONTENT_COMMENT_MODERATION",
                "POST" to "GLOW_POST_MODERATION",
            )
    }
}

data class ContentModerationProposalView(
    val requestId: Long,
    val status: String,
)
