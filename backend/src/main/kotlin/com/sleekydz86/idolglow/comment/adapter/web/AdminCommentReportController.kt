package com.sleekydz86.idolglow.comment.adapter.web

import com.sleekydz86.idolglow.comment.application.dto.AdminCommentModerationResult
import com.sleekydz86.idolglow.comment.application.dto.AdminCommentReportResult
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 댓글 신고", description = "신고된 댓글 목록과 가림 처리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/comments")
class AdminCommentReportController(
    private val commentModerationUseCase: CommentModerationUseCase,
) {
    @Operation(summary = "신고된 댓글 목록", description = "최근 신고 순. page 는 0부터 시작하고 size 는 1~50 입니다.")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/reports")
    fun findReports(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): OffsetPageResult<AdminCommentReportResult> =
        commentModerationUseCase.findReported(OffsetPageRequest.of(page, size))

    @Operation(summary = "댓글 가리기")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{commentId}/blind")
    fun blind(
        @PathVariable commentId: Long,
    ): AdminCommentModerationResult = commentModerationUseCase.blind(commentId)

    @Operation(summary = "댓글 가림 풀기", description = "신고 수는 그대로 둡니다.")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{commentId}/unblind")
    fun unblind(
        @PathVariable commentId: Long,
    ): AdminCommentModerationResult = commentModerationUseCase.unblind(commentId)
}
