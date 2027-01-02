package com.sleekydz86.idolglow.eventinfo.adapter.web

import com.sleekydz86.idolglow.eventinfo.adapter.web.dto.EventReadSwitchRequest
import com.sleekydz86.idolglow.eventinfo.application.EventMetaBackfillResult
import com.sleekydz86.idolglow.eventinfo.application.EventMetaReconciliationView
import com.sleekydz86.idolglow.eventinfo.application.EventReadRouteView
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchResult
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 공연 읽기 경로", description = "파트너 공연 조회를 읽는 곳을 원본과 조회용 데이터 사이에서 바꾸고 되돌린다")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/event-read-route")
class AdminEventReadRouteController(
    private val eventReadSwitchService: EventReadSwitchService,
) {
    @Operation(summary = "공연 읽기 경로 조회")
    @GetMapping
    fun route(): ResponseEntity<EventReadRouteView> = ResponseEntity.ok(eventReadSwitchService.route())

    @Operation(summary = "공연 원본과 조회용 데이터 대조", description = "차이 예시는 최대 20건만 보인다")
    @GetMapping("/reconciliation")
    fun reconcile(): ResponseEntity<EventMetaReconciliationView> = ResponseEntity.ok(eventReadSwitchService.reconcile())

    @Operation(summary = "공연 조회용 데이터 채우기", description = "원본은 바꾸지 않는다. 다시 실행하면 다른 것만 바꾼다")
    @PostMapping("/backfill")
    fun backfill(): ResponseEntity<EventMetaBackfillResult> = ResponseEntity.ok(eventReadSwitchService.backfill())

    @Operation(
        summary = "공연 읽기 경로 전환과 복귀",
        description =
            "PROJECTION 전환은 대조가 모두 같을 때만 된다. 다르면 409 EVENT_READ_SWITCH_MISMATCH. " +
                "차이가 모두 늦게 반영된 변경이면 그 공연만 채우고 최대 3번 다시 대조한다. " +
                "ORIGINAL 복귀는 대조 없이 된다. 이미 같은 경로이면 changed 가 false 이고 기록을 남기지 않는다",
    )
    @PutMapping
    fun change(
        @RequestBody request: EventReadSwitchRequest,
    ): ResponseEntity<EventReadSwitchResult> =
        ResponseEntity.ok(eventReadSwitchService.change(request.source, request.reason))
}
