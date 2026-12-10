package com.sleekydz86.idolglow.idolglowissue.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedPrincipalResolver
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.idolglowissue.adapter.web.request.ArchiveClassificationRequest
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArticleRankingUseCase
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationResponse
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicRankedArticleResponse
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleSort
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class IdolGlowArchiveGraphQlController(
    private val idolglowArticleRankingUseCase: IdolGlowArticleRankingUseCase,
    private val idolGlowArchiveClassificationService: IdolGlowArchiveClassificationService,
    private val authenticatedPrincipalResolver: AuthenticatedPrincipalResolver,
) {
    @QueryMapping
    fun archiveArticles(
        @Argument sort: String?,
        @Argument page: Int?,
        @Argument size: Int?,
        @Argument archiveGroup: String?,
        @Argument archiveSubMenu: String?,
    ): OffsetPageResult<PublicRankedArticleResponse> =
        idolglowArticleRankingUseCase.findArticles(
            IdolGlowArticleSort.fromCode(sort),
            OffsetPageRequest.of(page ?: DEFAULT_PAGE, size ?: DEFAULT_PAGE_SIZE),
            authenticatedPrincipalResolver.resolveOrNull()?.userId,
            ArchiveArticleFilter.of(archiveGroup, archiveSubMenu),
        )

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveClassification(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
    ): ArchiveClassificationResponse = idolGlowArchiveClassificationService.find(issueSlug, articleSlug)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun classifyArchiveArticle(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
        @Argument input: ArchiveClassificationRequest,
    ): ArchiveClassificationResponse {
        val command = ArchiveClassificationCommand(input.group, input.subMenu, input.membersOnly ?: false)
        return idolGlowArchiveClassificationService.classify(issueSlug, articleSlug, command)
    }

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun removeArchiveClassification(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
    ): Boolean {
        idolGlowArchiveClassificationService.remove(issueSlug, articleSlug)
        return true
    }

    companion object {
        private const val DEFAULT_PAGE = 0
        private const val DEFAULT_PAGE_SIZE = 12
    }
}
