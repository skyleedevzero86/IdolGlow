package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveLegacyImportService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportReconciliationResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 아카이브 이관", description = "화면 파일 콘텐츠를 DB 와 대조하는 API")
@PreAuthorize("hasAnyRole('OPERATOR','APPROVER','ADMIN')")
@RestController
@RequestMapping("/admin/archive/imports")
class AdminArchiveImportController(
    private val archiveLegacyImportService: ArchiveLegacyImportService,
) {
    @Operation(
        summary = "화면 파일 이관 대조",
        description =
            "DB 를 바꾸지 않고 원본 묶음의 학교·장소·템플릿 글을 판정합니다. " +
                "적용은 /admin/ops-changes 에 type ARCHIVE_LEGACY_IMPORT 요청을 만들고 다른 사람이 승인한 뒤 합니다.",
    )
    @GetMapping("/reconciliation")
    fun reconcile(): ResponseEntity<ArchiveImportReconciliationResponse> =
        ResponseEntity.ok(archiveLegacyImportService.reconcile())
}
