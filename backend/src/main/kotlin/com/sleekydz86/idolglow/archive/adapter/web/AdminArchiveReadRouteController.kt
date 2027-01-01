package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveReadSwitchRequest
import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillService
import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceBackfillResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReconciliationResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadRouteResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchHistoryResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 안내 장소 읽기 경로", description = "안내 장소 공개 목록을 읽는 곳을 종류별로 바꾸고 되돌리는 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/archive/read-routes")
class AdminArchiveReadRouteController(
    private val archiveReadSwitchService: ArchiveReadSwitchService,
    private val archivePlaceBackfillService: ArchivePlaceBackfillService,
) {
    @Operation(summary = "종류별 읽기 경로 조회")
    @GetMapping
    fun routes(): ResponseEntity<List<ArchiveReadRouteResponse>> = ResponseEntity.ok(archiveReadSwitchService.routes())

    @Operation(summary = "전환과 복귀 기록 조회", description = "최신순으로 최대 100건입니다.")
    @GetMapping("/history")
    fun history(): ResponseEntity<List<ArchiveReadSwitchHistoryResponse>> =
        ResponseEntity.ok(archiveReadSwitchService.history())

    @Operation(summary = "원본과 조회용 데이터 대조")
    @GetMapping("/{kind}/reconciliation")
    fun reconcile(
        @PathVariable kind: String,
    ): ResponseEntity<ArchivePlaceReconciliationResponse> = ResponseEntity.ok(archiveReadSwitchService.reconcile(kind))

    @Operation(summary = "조회용 데이터 채우기", description = "원본은 바꾸지 않습니다. 다시 실행하면 다른 것만 바꿉니다.")
    @PostMapping("/{kind}/backfill")
    fun backfill(
        @PathVariable kind: String,
    ): ResponseEntity<ArchivePlaceBackfillResponse> = ResponseEntity.ok(archivePlaceBackfillService.backfill(kind))

    @Operation(
        summary = "읽기 경로 전환과 복귀",
        description =
            "PROJECTION 전환은 대조가 모두 같을 때만 됩니다. 다르면 409 ARCHIVE_READ_SWITCH_MISMATCH 입니다. " +
                "차이가 모두 늦게 반영된 수정이면 그 장소만 채우고 최대 3번 다시 대조합니다. " +
                "ORIGINAL 복귀는 대조 없이 됩니다. 이미 같은 경로이면 changed 가 false 이고 기록을 남기지 않습니다.",
    )
    @PutMapping("/{kind}")
    fun change(
        @PathVariable kind: String,
        @RequestBody request: ArchiveReadSwitchRequest,
    ): ResponseEntity<ArchiveReadSwitchResponse> =
        ResponseEntity.ok(archiveReadSwitchService.change(kind, request.source, request.reason))
}
