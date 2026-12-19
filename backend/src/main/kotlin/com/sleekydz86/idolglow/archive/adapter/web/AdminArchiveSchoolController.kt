package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveContentStatusRequest
import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveSchoolRequest
import com.sleekydz86.idolglow.archive.application.ArchiveContentStatusService
import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolPageResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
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

@Tag(name = "관리자 아카이브 학교", description = "아카이브 학교 관리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/archive/schools")
class AdminArchiveSchoolController(
    private val archiveSchoolAdminService: ArchiveSchoolAdminService,
    private val archiveContentStatusService: ArchiveContentStatusService,
) {
    @Operation(summary = "아카이브 학교 목록 조회")
    @GetMapping
    fun findSchools(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): ResponseEntity<ArchiveSchoolPageResponse> = ResponseEntity.ok(archiveSchoolAdminService.findSchools(page, size))

    @Operation(summary = "아카이브 학교 단건 조회")
    @GetMapping("/{schoolId}")
    fun findSchool(
        @PathVariable schoolId: Long,
    ): ResponseEntity<ArchiveSchoolResponse> = ResponseEntity.ok(archiveSchoolAdminService.findSchool(schoolId))

    @Operation(summary = "아카이브 학교 등록")
    @PostMapping
    fun createSchool(
        @Valid @RequestBody request: ArchiveSchoolRequest,
    ): ResponseEntity<ArchiveSchoolResponse> {
        val created = archiveSchoolAdminService.createSchool(request.toInput())
        return ResponseEntity.created(URI.create("/admin/archive/schools/${created.id}")).body(created)
    }

    @Operation(summary = "아카이브 학교 수정")
    @PutMapping("/{schoolId}")
    fun updateSchool(
        @PathVariable schoolId: Long,
        @Valid @RequestBody request: ArchiveSchoolRequest,
    ): ResponseEntity<ArchiveSchoolResponse> =
        ResponseEntity.ok(archiveSchoolAdminService.updateSchool(schoolId, request.toInput()))

    @Operation(
        summary = "아카이브 학교 공개 상태 변경",
        description = "status 는 DRAFT, PUBLISHED, HIDDEN 중 하나입니다. 다른 값은 400 ARCHIVE_CONTENT_STATUS_INVALID 입니다.",
    )
    @PatchMapping("/{schoolId}/status")
    fun changeStatus(
        @PathVariable schoolId: Long,
        @RequestBody request: ArchiveContentStatusRequest,
    ): ResponseEntity<ArchiveSchoolResponse> = 
        ResponseEntity.ok(archiveContentStatusService.changeSchoolStatus(schoolId, request.status))

    @Operation(summary = "아카이브 학교 삭제")
    @DeleteMapping("/{schoolId}")
    fun deleteSchool(
        @PathVariable schoolId: Long,
    ): ResponseEntity<Void> {
        archiveSchoolAdminService.deleteSchool(schoolId)
        return ResponseEntity.noContent().build()
    }
}
