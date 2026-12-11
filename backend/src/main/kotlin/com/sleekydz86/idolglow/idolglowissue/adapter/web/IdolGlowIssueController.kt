package com.sleekydz86.idolglow.idolglowissue.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedPrincipalResolver
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowPublicUseCase
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArticleReader
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicIssueArticleResponse
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicIssueDetailResponse
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicIssueFilterResponse
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicIssueSearchQuery
import com.sleekydz86.idolglow.idolglowissue.application.dto.PublicIssueSummaryResponse
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "웹진", description = "발행된 Idol Glow 웹진 호·기사 공개 조회 API")
@RestController
@RequestMapping("/api/idolglow/issues")
class IdolGlowIssueController(
    private val idolglowPublicUseCase: IdolGlowPublicUseCase,
    private val authenticatedPrincipalResolver: AuthenticatedPrincipalResolver,
) {
    @Operation(summary = "발행된 웹진 호 목록 조회")
    @GetMapping
    fun findIssues(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "$DEFAULT_PAGE_SIZE") size: Int,
        @RequestParam(required = false) year: Int?,
        @RequestParam(required = false) month: Int?,
        @RequestParam(required = false) volume: Int?,
        @RequestParam(required = false) keyword: String?,
    ): OffsetPageResult<PublicIssueSummaryResponse> =
        idolglowPublicUseCase.findIssues(
            PublicIssueSearchQuery(year = year, month = month, volume = volume, keyword = keyword),
            OffsetPageRequest.of(page, size),
        )

    @Operation(summary = "발행된 웹진 호 찾기 조건 조회")
    @GetMapping("/filters")
    fun findFilters(): PublicIssueFilterResponse = idolglowPublicUseCase.findFilters()

    @Operation(summary = "발행된 웹진 호 상세 조회")
    @GetMapping("/{issueSlug}")
    fun findIssue(
        @PathVariable issueSlug: String,
    ): PublicIssueDetailResponse = idolglowPublicUseCase.findIssue(issueSlug)

    @Operation(
        summary = "발행된 웹진 기사 상세 조회",
        description = "회원 전용 아카이브 글은 이용권 회원·관리자·운영자에게만 본문을 주고, 그 밖에는 본문을 비우고 locked 를 true 로 준다.",
    )
    @GetMapping("/{issueSlug}/articles/{articleSlug}")
    fun findArticle(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
    ): PublicIssueArticleResponse = idolglowPublicUseCase.findArticle(issueSlug, articleSlug, reader())

    private fun reader(): ArticleReader {
        val principal = authenticatedPrincipalResolver.resolveOrNull() ?: return ArticleReader.VISITOR
        return ArticleReader(userId = principal.userId, staff = principal.roles.any(STAFF_ROLES::contains))
    }

    companion object {
        private const val DEFAULT_PAGE_SIZE = 10
        private val STAFF_ROLES = setOf(UserRole.ADMIN.name, UserRole.OPERATOR.name)
    }
}
