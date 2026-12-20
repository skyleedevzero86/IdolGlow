package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterReprocessed
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterView
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklog
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 아카이브 실패 목록", description = "처리기가 반영하지 못한 아카이브 변경 조회·다시 처리")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/archive/dead-letters")
class AdminArchiveDeadLetterController(
    private val archiveDeadLetterService: ArchiveDeadLetterService,
) {
    @Operation(summary = "실패 목록", description = "최근 100건. pendingOnly=true 면 아직 다시 처리하지 않은 것만")
    @GetMapping
    fun list(
        @RequestParam(defaultValue = "true") pendingOnly: Boolean,
    ): ResponseEntity<List<ArchiveDeadLetterView>> = ResponseEntity.ok(archiveDeadLetterService.list(pendingOnly))

    @Operation(
        summary = "적체 요약",
        description = "중계 켜짐 여부, 미전송 수, 가장 오래된 미전송 시각, 다시 처리하지 않은 실패 수, 오래된 미전송 20건. 변경 내용은 넣지 않는다",
    )
    @GetMapping("/backlog")
    fun backlog(): ResponseEntity<StreamBacklog> = ResponseEntity.ok(archiveDeadLetterService.backlog())

    @Operation(summary = "실패 건 다시 처리", description = "원래 처리기로 한 번 더 처리한다. 한 건은 한 번만 다시 처리할 수 있다")
    @PostMapping("/{id}/reprocess")
    fun reprocess(
        @PathVariable id: Long,
    ): ResponseEntity<ArchiveDeadLetterReprocessed> = ResponseEntity.ok(archiveDeadLetterService.reprocess(id))
}
