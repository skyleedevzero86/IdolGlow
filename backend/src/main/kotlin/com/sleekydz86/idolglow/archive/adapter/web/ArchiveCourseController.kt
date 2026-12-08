package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveCourseQueryService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveCourseResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "아카이브 추천 강좌", description = "발행된 아카이브 추천 강좌 상세 조회 API")
@RestController
@RequestMapping("/api/idolglow/issues/{issueSlug}/articles/{articleSlug}/course")
class ArchiveCourseController(
    private val archiveCourseQueryService: ArchiveCourseQueryService,
) {
    @Operation(
        summary = "발행된 추천 강좌 상세 조회",
        description = "로그인 없이 볼 수 있습니다. 발행 전인 호의 글이거나 강좌 상세가 없으면 404 입니다.",
    )
    @GetMapping
    fun findCourse(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
    ): ArchiveCourseResponse = archiveCourseQueryService.findPublishedCourse(issueSlug, articleSlug)
}
