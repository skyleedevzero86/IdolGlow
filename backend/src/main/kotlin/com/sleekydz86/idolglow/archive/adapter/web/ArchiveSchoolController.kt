package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolPageResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "아카이브 학교", description = "로그인 없이 읽는 아카이브 학교 조회 API")
@RestController
@RequestMapping("/api/idolglow/archive/schools")
class ArchiveSchoolController(
    private val archiveSchoolAdminService: ArchiveSchoolAdminService,
) {
    @Operation(summary = "아카이브 학교 목록 조회")
    @GetMapping
    fun findSchools(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): ResponseEntity<ArchiveSchoolPageResponse> = 
        ResponseEntity.ok(archiveSchoolAdminService.findSchools(page, size, publishedOnly = true))

    @Operation(summary = "아카이브 학교 단건 조회", description = "없는 학교는 404 ARCHIVE_SCHOOL_NOT_FOUND 입니다.")
    @GetMapping("/{schoolId}")
    fun findSchool(
        @PathVariable schoolId: Long,
    ): ResponseEntity<ArchiveSchoolResponse> = 
        ResponseEntity.ok(archiveSchoolAdminService.findSchool(schoolId, publishedOnly = true))
}
