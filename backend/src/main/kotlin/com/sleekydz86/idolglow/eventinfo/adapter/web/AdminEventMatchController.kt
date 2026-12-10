package com.sleekydz86.idolglow.eventinfo.adapter.web

import com.sleekydz86.idolglow.eventinfo.application.EventMatchComparisonView
import com.sleekydz86.idolglow.eventinfo.application.EventMatchConflictPage
import com.sleekydz86.idolglow.eventinfo.application.EventMatchReviewService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 공연 매칭 검토", description = "같은 공연인지 애매해 사람의 확인을 기다리는 공급처 원본을 본다")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/event-matches")
class AdminEventMatchController(
    private val eventMatchReviewService: EventMatchReviewService,
) {
    @Operation(
        summary = "검토 대기 원본 목록",
        description = "매칭 상태가 CANDIDATE, CONFLICT 인 원본을 20건씩 준다. 쪽 번호는 1부터이고 1보다 작으면 400",
    )
    @GetMapping
    fun list(
        @RequestParam(defaultValue = "1") page: Int,
    ): ResponseEntity<EventMatchConflictPage> = ResponseEntity.ok(eventMatchReviewService.listConflictPage(page))

    @Operation(
        summary = "두 원본 비교",
        description = "대상은 공급처|공급처ID 형식이다. 형식이 틀리거나 원본이 없으면 400",
    )
    @GetMapping("/compare")
    fun compare(
        @RequestParam left: String,
        @RequestParam right: String,
    ): ResponseEntity<EventMatchComparisonView> = ResponseEntity.ok(eventMatchReviewService.compare(left, right))
}
