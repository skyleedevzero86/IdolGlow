package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveSearchQueryService
import com.sleekydz86.idolglow.archive.application.ArchiveSearchReconcileService
import com.sleekydz86.idolglow.archive.application.ArchiveSearchReindexService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReconcileResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReindexResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchRepairResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 아카이브 검색", description = "아카이브 글·학교 검색과 색인 다시 만들기 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/archive/search")
class AdminArchiveSearchController(
    private val archiveSearchQueryService: ArchiveSearchQueryService,
    private val archiveSearchReindexService: ArchiveSearchReindexService,
    private val archiveSearchReconcileService: ArchiveSearchReconcileService,
) {
    @Operation(
        summary = "아카이브 글과 학교 검색",
        description = "발행 전인 호의 글도 나오며 published 가 false 입니다. q, size, group, subMenu, targetType 의 규칙은 방문자 검색과 같습니다.",
    )
    @GetMapping
    fun search(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) group: String?,
        @RequestParam(required = false) subMenu: String?,
        @RequestParam(required = false) targetType: String?,
    ): ResponseEntity<ArchiveSearchResponse> {
        val filter = ArchiveArticleFilter.of(group, subMenu)
        val type = ArchiveTargetType.ofSearchCode(targetType)
        return ResponseEntity.ok(archiveSearchQueryService.searchForAdmins(q, size, filter, type))
    }

    @Operation(
        summary = "아카이브 검색 색인 다시 만들기",
        description = "지금 있는 아카이브 글과 학교를 모두 다시 색인합니다. 색인에 더 높은 버전이 있으면 건너뜁니다.",
    )
    @PostMapping("/reindex")
    fun reindex(): ResponseEntity<ArchiveSearchReindexResponse> =
        ResponseEntity.ok(archiveSearchReindexService.reindexAll())

    @Operation(
        summary = "아카이브 DB 와 검색 색인 대조",
        description = "DB 기준으로 누락·버전 불일치·번역 불일치·고아 문서 수를 셉니다. 대상 ID 는 유형마다 최대 20개만 보입니다.",
    )
    @GetMapping("/reconcile")
    fun reconcile(): ResponseEntity<ArchiveSearchReconcileResponse> =
        ResponseEntity.ok(archiveSearchReconcileService.reconcile())

    @Operation(
        summary = "아카이브 검색 색인 부분 복구",
        description = "대조에서 차이가 난 문서만 DB 기준으로 다시 색인하고, 고아 문서는 삭제 표시로 바꿉니다. 지우지 않습니다.",
    )
    @PostMapping("/repair")
    fun repair(): ResponseEntity<ArchiveSearchRepairResponse> =
        ResponseEntity.ok(archiveSearchReconcileService.repair())
}
