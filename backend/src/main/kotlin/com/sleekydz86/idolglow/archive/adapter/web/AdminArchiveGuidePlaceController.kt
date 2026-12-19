package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveContentStatusRequest
import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveGuidePlaceRequest
import com.sleekydz86.idolglow.archive.application.ArchiveContentStatusService
import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.net.URI

@Tag(name = "관리자 아카이브 안내 장소", description = "K-Guide 가게·장소·지역 관리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/archive/guide-places")
class AdminArchiveGuidePlaceController(
    private val archiveGuidePlaceService: ArchiveGuidePlaceService,
    private val archiveContentStatusService: ArchiveContentStatusService,
) {
    @Operation(summary = "아카이브 안내 장소 목록 조회")
    @GetMapping
    fun findPlaces(
        @RequestParam(required = false) kind: String?,
    ): ResponseEntity<List<ArchiveGuidePlaceResponse>> = ResponseEntity.ok(archiveGuidePlaceService.findPlaces(kind))

    @Operation(
        summary = "아카이브 안내 장소 등록",
        description = "같은 종류에 같은 고유 이름이 있으면 409 ARCHIVE_GUIDE_PLACE_DUPLICATE 입니다.",
    )
    @PostMapping
    fun createPlace(
        @RequestBody request: ArchiveGuidePlaceRequest,
    ): ResponseEntity<ArchiveGuidePlaceResponse> {
        val created = archiveGuidePlaceService.createPlace(request.toInput())
        return ResponseEntity.created(URI.create("/admin/archive/guide-places/${created.id}")).body(created)
    }

    @Operation(summary = "아카이브 안내 장소 수정", description = "종류와 고유 이름은 바꿀 수 없습니다.")
    @PutMapping("/{placeId}")
    fun updatePlace(
        @PathVariable placeId: Long,
        @RequestBody request: ArchiveGuidePlaceRequest,
    ): ResponseEntity<ArchiveGuidePlaceResponse> =
        ResponseEntity.ok(archiveGuidePlaceService.updatePlace(placeId, request.toInput()))

    @Operation(
        summary = "아카이브 안내 장소 공개 상태 변경",
        description = "status 는 DRAFT, PUBLISHED, HIDDEN 중 하나입니다. 다른 값은 400 ARCHIVE_CONTENT_STATUS_INVALID 입니다.",
    )
    @PatchMapping("/{placeId}/status")
    fun changeStatus(
        @PathVariable placeId: Long,
        @RequestBody request: ArchiveContentStatusRequest,
    ): ResponseEntity<ArchiveGuidePlaceResponse> = 
        ResponseEntity.ok(archiveContentStatusService.changePlaceStatus(placeId, request.status))

    @Operation(
        summary = "아카이브 안내 장소 삭제",
        description = "동네가 남아 있는 지역은 409 ARCHIVE_GUIDE_PLACE_IN_USE 입니다.",
    )
    @DeleteMapping("/{placeId}")
    fun deletePlace(
        @PathVariable placeId: Long,
    ): ResponseEntity<Void> {
        archiveGuidePlaceService.deletePlace(placeId)
        return ResponseEntity.noContent().build()
    }
}
