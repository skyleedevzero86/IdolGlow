package com.sleekydz86.idolglow.eventinfo.adapter.web

import com.sleekydz86.idolglow.eventinfo.application.EventSearchReconcileResult
import com.sleekydz86.idolglow.eventinfo.application.EventSearchReconcileService
import com.sleekydz86.idolglow.eventinfo.application.EventSearchReindexResult
import com.sleekydz86.idolglow.eventinfo.application.EventSearchReindexService
import com.sleekydz86.idolglow.eventinfo.application.EventSearchRepairResult
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 공연 검색 색인", description = "공연 검색 색인을 처음 채우거나 망가졌을 때 다시 만든다")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/event-search")
class AdminEventSearchController(
    private val eventSearchReindexService: EventSearchReindexService,
    private val eventSearchReconcileService: EventSearchReconcileService,
) {
    @Operation(
        summary = "검색 색인 다시 만들기",
        description = "대표 공연 전부를 지금 버전으로 다시 넣는다. 더 새 버전이 이미 들어 있으면 stale로 센다. 검색이 꺼져 있으면 503",
    )
    @PostMapping("/reindex")
    fun reindex(): ResponseEntity<EventSearchReindexResult> = ResponseEntity.ok(eventSearchReindexService.reindexAll())

    @Operation(
        summary = "공연 DB 와 검색 색인 대조",
        description = "DB 기준으로 누락·버전 불일치·내용 불일치·고아 문서 수를 센다. 공통 번호는 유형마다 최대 20개만 보인다",
    )
    @GetMapping("/reconcile")
    fun reconcile(): ResponseEntity<EventSearchReconcileResult> =
        ResponseEntity.ok(eventSearchReconcileService.reconcile())

    @Operation(
        summary = "공연 검색 색인 부분 복구",
        description = "차이가 난 공연만 DB 기준으로 다시 넣고, DB 에 없는 문서는 지우지 않고 삭제 표시로 바꿔 검색에서 뺀다",
    )
    @PostMapping("/repair")
    fun repair(): ResponseEntity<EventSearchRepairResult> = ResponseEntity.ok(eventSearchReconcileService.repair())
}
