package com.sleekydz86.idolglow.comment.adapter.graphql

import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReportUseCase
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class CommentReactionGraphQlController(
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val commentReactionUseCase: CommentReactionUseCase,
    private val commentReportUseCase: CommentReportUseCase,
    private val commentModerationUseCase: CommentModerationUseCase,
) {
    @PreAuthorize("isAuthenticated()")
    @MutationMapping
    fun setCommentReaction(
        @Argument commentId: String,
        @Argument reaction: String,
    ): CommentReactionGraphQlResponse =
        CommentReactionGraphQlResponse.from(
            commentReactionUseCase.react(
                commentId.toGraphQlIdLong("commentId"),
                authenticatedUserIdResolver.resolveRequired(),
                CommentReaction.parse(reaction),
            ),
        )

    @PreAuthorize("isAuthenticated()")
    @MutationMapping
    fun reportComment(
        @Argument commentId: String,
        @Argument reason: String?,
    ): CommentReportGraphQlResponse =
        CommentReportGraphQlResponse.from(
            commentReportUseCase.report(
                commentId.toGraphQlIdLong("commentId"),
                authenticatedUserIdResolver.resolveRequired(),
                reason,
            ),
        )

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminCommentReports(
        @Argument page: Int,
        @Argument size: Int,
    ): AdminCommentReportPageGraphQlResponse =
        AdminCommentReportPageGraphQlResponse.from(
            commentModerationUseCase.findReported(OffsetPageRequest.of(page, size)),
        )

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun adminBlindComment(
        @Argument commentId: String,
    ): AdminCommentModerationGraphQlResponse =
        AdminCommentModerationGraphQlResponse.from(
            commentModerationUseCase.blind(commentId.toGraphQlIdLong("commentId")),
        )

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun adminUnblindComment(
        @Argument commentId: String,
    ): AdminCommentModerationGraphQlResponse =
        AdminCommentModerationGraphQlResponse.from(
            commentModerationUseCase.unblind(commentId.toGraphQlIdLong("commentId")),
        )
}
