package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveCourseRequest
import com.sleekydz86.idolglow.archive.application.ArchiveCourseAdminService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveCourseResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 아카이브 추천 강좌", description = "아카이브 추천 강좌 상세 관리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/issues/{issueSlug}/articles/{articleSlug}/archive/course")
class AdminArchiveCourseController(
    private val archiveCourseAdminService: ArchiveCourseAdminService,
) {
    @Operation(summary = "추천 강좌 상세 조회")
    @GetMapping
    fun findCourse(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
    ): ResponseEntity<ArchiveCourseResponse> =
        ResponseEntity.ok(archiveCourseAdminService.findCourse(issueSlug, articleSlug))

    @Operation(
        summary = "추천 강좌 상세 넣기·고치기",
        description = "하위 메뉴가 glowRecommendedCourse 인 아카이브 글에만 넣을 수 있습니다. 이미 있으면 고칩니다.",
    )
    @PutMapping
    fun putCourse(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
        @RequestBody request: ArchiveCourseRequest,
    ): ResponseEntity<ArchiveCourseResponse> =
        ResponseEntity.ok(archiveCourseAdminService.putCourse(issueSlug, articleSlug, request.toDraft()))

    @Operation(
        summary = "추천 강좌 상세만 지우기",
        description = "글의 아카이브 분류는 그대로 두고 강좌 상세만 지웁니다. 강좌 상세가 없으면 404 입니다.",
    )
    @DeleteMapping
    fun removeCourse(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
    ): ResponseEntity<Void> {
        archiveCourseAdminService.removeCourse(issueSlug, articleSlug)
        return ResponseEntity.noContent().build()
    }
}
