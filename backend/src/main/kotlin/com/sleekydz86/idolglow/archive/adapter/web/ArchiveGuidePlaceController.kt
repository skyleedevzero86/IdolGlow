package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.adapter.web.request.ArchivePlaceViewRequest
import com.sleekydz86.idolglow.archive.application.ArchivePlaceStatsService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceRankingResponse
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceVisitor
import com.sleekydz86.idolglow.global.support.ClientIp
import com.sleekydz86.idolglow.visit.domain.VisitorId
import jakarta.servlet.http.HttpServletRequest
import org.springframework.web.bind.annotation.CookieValue
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReviewResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceStatsResponse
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
    private val archivePlaceStatsService: ArchivePlaceStatsService,
    private val archivePlaceViewService: ArchivePlaceViewService,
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

    @Operation(
        summary = "안내 장소 실제 기록 집계",
        description = "연결 상품의 후기·이벤트 할인·확정 예약에서 계산합니다. 연결이 없거나 기록이 없으면 빈 값입니다.",
    )
    @GetMapping("/stats")
    fun findStats(
        @RequestParam(required = false) kind: String?,
    ): ResponseEntity<ArchivePlaceStatsResponse> = ResponseEntity.ok(archivePlaceStatsService.stats(kind))

    @Operation(
        summary = "안내 장소 연결 상품의 최근 후기",
        description = "숨긴 후기와 탈퇴 회원 후기는 빼고 최신순입니다. size 는 1~10, 비우면 3 입니다.",
    )
    @GetMapping("/reviews")
    fun findReviews(
        @RequestParam(required = false) kind: String?,
        @RequestParam(required = false) size: Int?,
    ): ResponseEntity<List<ArchivePlaceReviewResponse>> =
        ResponseEntity.ok(archivePlaceStatsService.reviews(kind, size))

    @Operation(
        summary = "안내 장소 열람 기록",
        description =
            "화면 언어별 하루 열람 수를 1 올립니다. 같은 방문자·장소·언어는 하루 한 번만 셉니다. " +
                "방문자는 서버가 발급한 ig_vid 쿠키로, 없거나 발급되지 않은 값이면 접속 주소로 구분합니다. " +
                "접속 주소마다 분당 요청 수를 제한하며 넘은 요청과 중복 요청도 204 이지만 세지 않습니다. " +
                "회원 번호나 접속 주소 원문은 저장하지 않습니다. locale 이 ko, en, ja, zh 가 아니면 400 ARCHIVE_GUIDE_PLACE_INVALID, " +
                "없거나 공개되지 않은 장소는 404 ARCHIVE_GUIDE_PLACE_NOT_FOUND 입니다.",
    )
    @PostMapping("/{placeId}/views")
    fun recordView(
        @PathVariable placeId: Long,
        @RequestBody request: ArchivePlaceViewRequest,
        @CookieValue(name = VisitorId.COOKIE_NAME, required = false) rawVisitorId: String?,
        servletRequest: HttpServletRequest,
    ): ResponseEntity<Void> {
        val visitor = ArchivePlaceVisitor(VisitorId.normalizeOrNull(rawVisitorId), ClientIp.of(servletRequest))
        archivePlaceViewService.record(placeId, request.locale, visitor)
        return ResponseEntity.noContent().build()
    }

    @Operation(
        summary = "화면 언어 기준 인기 순위",
        description =
            "최근 30일 그 언어 화면의 열람 수로 상위 10곳을 줍니다. 열람 수 합이 30 미만이면 status 가 COLLECTING 이고 " +
                "순위를 만들지 않습니다. 기록 시작 전 기간은 세지 않습니다.",
    )
    @GetMapping("/ranking")
    fun findRanking(
        @RequestParam(required = false) kind: String?,
        @RequestParam(required = false) locale: String?,
    ): ResponseEntity<ArchivePlaceRankingResponse> = ResponseEntity.ok(archivePlaceViewService.ranking(kind, locale))
}
