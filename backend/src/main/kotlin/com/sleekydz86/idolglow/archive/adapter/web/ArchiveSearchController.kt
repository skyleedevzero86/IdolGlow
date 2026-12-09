package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveSearchQueryService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "아카이브 검색", description = "로그인 없이 쓰는 아카이브 글·학교 검색 API")
@RestController
@RequestMapping("/api/idolglow/archive/search")
class ArchiveSearchController(
    private val archiveSearchQueryService: ArchiveSearchQueryService,
) {
    @Operation(
        summary = "아카이브 글과 학교 검색",
        description =
            "제목(학교는 이름), 요약, 태그에서 찾습니다. q 는 앞뒤 공백을 뺀 1~100자입니다. " +
                "size 는 없으면 20 이고 1 보다 작으면 1, 50 보다 크면 50 으로 맞춥니다. " +
                "발행 전인 호의 글은 나오지 않습니다. 회원 전용 글은 membersOnly 가 true 로 나옵니다. " +
                "검색이 꺼져 있으면 503 ARCHIVE_SEARCH_DISABLED 입니다. " +
                "group 과 subMenu 를 주면 그 묶음과 하위 메뉴 안에서만 찾습니다. " +
                "모르는 값이거나 subMenu 만 주면 400 ARCHIVE_CLASSIFICATION_INVALID 입니다. " +
                "targetType 에 ARTICLE 이나 SCHOOL 을 주면 그 종류만 찾습니다. " +
                "다른 값이면 400 ARCHIVE_SEARCH_TARGET_TYPE_INVALID 입니다.",
    )
    @GetMapping
    fun search(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) group: String?,
        @RequestParam(required = false) subMenu: String?,
        @RequestParam(required = false) targetType: String?,
    ): ResponseEntity<ArchiveSearchResponse> {
        val filter = ArchiveArticleFilter.of(group, subMenu)
        val type = ArchiveTargetType.ofSearchCode(targetType)
        return ResponseEntity.ok(archiveSearchQueryService.searchForVisitors(q, size, filter, type))
    }
}
