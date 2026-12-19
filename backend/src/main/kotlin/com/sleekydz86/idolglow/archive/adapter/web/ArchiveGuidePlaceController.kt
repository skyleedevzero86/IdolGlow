package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "아카이브 안내 장소", description = "로그인 없이 읽는 K-Guide 가게·장소·지역 조회 API")
@RestController
@RequestMapping("/api/idolglow/archive/guide-places")
class ArchiveGuidePlaceController(
    private val archiveGuidePlaceService: ArchiveGuidePlaceService,
) {
    @Operation(
        summary = "아카이브 안내 장소 목록 조회",
        description =
            "kind 는 FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY 중 하나입니다. " +
                "다른 값은 400 ARCHIVE_GUIDE_PLACE_INVALID 입니다.",
    )
    @GetMapping
    fun findPlaces(
        @RequestParam(required = false) kind: String?,
    ): ResponseEntity<List<ArchiveGuidePlaceResponse>> = 
        ResponseEntity.ok(archiveGuidePlaceService.findPlaces(kind, publishedOnly = true))
}
