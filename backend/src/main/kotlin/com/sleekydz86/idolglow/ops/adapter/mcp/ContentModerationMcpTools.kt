package com.sleekydz86.idolglow.ops.adapter.mcp

import com.sleekydz86.idolglow.ops.application.ContentModerationProposalView
import com.sleekydz86.idolglow.ops.application.ContentModerationReviewService
import com.sleekydz86.idolglow.ops.application.ReportedContentView
import org.springframework.ai.mcp.annotation.McpTool
import org.springframework.ai.mcp.annotation.McpToolParam
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = ["spring.ai.mcp.server.enabled"], havingValue = "true")
class ContentModerationMcpTools(
    private val contentModerationReviewService: ContentModerationReviewService,
) {
    @McpTool(
        name = "list_reported_contents",
        description =
            "신고된 콘텐츠 댓글과 GLOW 게시글을 최대 50건 조회한다. 자동 가림, 신고 수, 최근 신고 순이다. " +
                "작성자와 신고자 정보는 포함하지 않는다. 본문은 2000자까지만 준다.",
    )
    fun listReportedContents(): List<ReportedContentView> = contentModerationReviewService.listReported()

    @McpTool(
        name = "propose_content_moderation",
        description =
            "댓글이나 게시글의 가리기 또는 가림 풀기 요청만 만든다. 콘텐츠는 바꾸지 않으며 " +
                "다른 승인자가 승인하고 적용한 뒤에만 반영된다.",
    )
    fun proposeContentModeration(
        @McpToolParam(description = "대상 종류. COMMENT 또는 POST", required = true) targetType: String,
        @McpToolParam(description = "대상 ID", required = true) targetId: Long,
        @McpToolParam(description = "처리. BLIND 또는 UNBLIND", required = true) action: String,
        @McpToolParam(description = "판단 근거. 앞뒤 공백을 뺀 1자 이상 500자 이하", required = true) reason: String,
    ): ContentModerationProposalView = contentModerationReviewService.propose(targetType, targetId, action, reason)
}
