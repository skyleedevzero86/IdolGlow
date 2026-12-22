package com.sleekydz86.idolglow.ops.adapter.web

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentDetailView
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentQueryService
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentSummaryView
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "운영 장애 기록", description = "운영 장애 기록, 수집 근거, AI 분석, 복구 실행과 확인 결과 조회")
@RestController
@RequestMapping("/admin/ops-incidents")
@PreAuthorize("hasAnyRole('OPERATOR','APPROVER','ADMIN')")
class AdminOpsIncidentController(
    private val queryService: OpsIncidentQueryService,
) {
    @Operation(summary = "장애 기록 목록", description = "최근 50건")
    @GetMapping
    fun list(): ResponseEntity<List<OpsIncidentSummaryView>> = ResponseEntity.ok(queryService.list())

    @Operation(summary = "장애 기록 상세", description = "수집 근거와 AI 분석은 다른 칸으로 준다")
    @GetMapping("/{incidentId}")
    fun detail(
        @PathVariable incidentId: Long,
    ): ResponseEntity<OpsIncidentDetailView> = ResponseEntity.ok(queryService.detail(incidentId))
}
