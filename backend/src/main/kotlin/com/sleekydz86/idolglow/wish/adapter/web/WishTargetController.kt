package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.wish.adapter.web.request.EventInfoWishRequest
import com.sleekydz86.idolglow.wish.application.WishStatusService
import com.sleekydz86.idolglow.wish.application.WishToggleService
import com.sleekydz86.idolglow.wish.application.dto.EventInfoWishCommand
import com.sleekydz86.idolglow.wish.application.dto.WishStatusesResponse
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "위시", description = "위시(찜) 관련 API")
@RequestMapping("/wishes")
@RestController
class WishTargetController(
    private val wishToggleService: WishToggleService,
    private val wishStatusService: WishStatusService,
) {
    @Operation(
        summary = "공연 찜 켜고 끄기",
        description =
            "공연 정보 찜을 켜거나 끕니다. 켤 때 본문의 제목·이미지·기간을 함께 저장합니다. " +
                "종료일이 오늘보다 앞선 공연은 새로 찜할 수 없고, 이미 켠 찜은 언제나 끌 수 있습니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "찜 상태를 바꿈"),
            ApiResponse(responseCode = "400", description = "WISH_TITLE_INVALID"),
            ApiResponse(responseCode = "401", description = "로그인 필요"),
            ApiResponse(responseCode = "409", description = "WISH_TARGET_ENDED 또는 WISH_CONFLICT"),
        ],
    )
    @PostMapping("/event-info/{source}/{contentId}")
    fun toggleEventInfoWish(
        @Parameter(hidden = true) @LoginUser userId: Long,
        @Parameter(description = "공연 출처", example = "KOPIS_PBLPRFR") @PathVariable source: String,
        @Parameter(description = "출처의 공연 ID", example = "PF307659") @PathVariable contentId: String,
        @RequestBody(required = false) request: EventInfoWishRequest?,
    ): WishToggleResponse =
        wishToggleService.toggleEventInfo(
            userId,
            EventInfoWishCommand(
                source = source,
                contentId = contentId,
                title = request?.title,
                imageUrl = request?.imageUrl,
                startDate = request?.startDate,
                endDate = request?.endDate,
            ),
        )

    @Operation(
        summary = "응모 행사 찜 켜고 끄기",
        description = "응모 행사 찜을 켜거나 끕니다. 응모 마감 시각이 지난 행사는 새로 찜할 수 없습니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "찜 상태를 바꿈"),
            ApiResponse(responseCode = "401", description = "로그인 필요"),
            ApiResponse(responseCode = "404", description = "응모 행사를 찾을 수 없음"),
            ApiResponse(responseCode = "409", description = "WISH_TARGET_ENDED 또는 WISH_CONFLICT"),
        ],
    )
    @PostMapping("/lucky-draws/{luckyDrawId}")
    fun toggleLuckyDrawWish(
        @Parameter(hidden = true) @LoginUser userId: Long,
        @Parameter(description = "응모 행사 ID", example = "1") @PathVariable luckyDrawId: Long,
    ): WishToggleResponse = wishToggleService.toggleLuckyDraw(userId, luckyDrawId)

    @Operation(
        summary = "여러 카드의 찜 상태",
        description =
            "상품 번호, 공연 키(출처:공연ID), 응모 행사 번호를 쉼표로 받아 찜 여부와 끝났는지를 한 번에 줍니다. " +
                "종류마다 50개까지입니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "조회 성공"),
            ApiResponse(responseCode = "400", description = "WISH_STATUS_TOO_MANY"),
            ApiResponse(responseCode = "401", description = "로그인 필요"),
        ],
    )
    @GetMapping("/status")
    fun findWishStatuses(
        @Parameter(hidden = true) @LoginUser userId: Long,
        @RequestParam(required = false) productIds: List<Long>?,
        @RequestParam(required = false) eventKeys: List<String>?,
        @RequestParam(required = false) luckyDrawIds: List<Long>?,
    ): WishStatusesResponse =
        wishStatusService.statuses(
            userId,
            productIds.orEmpty(),
            eventKeys.orEmpty(),
            luckyDrawIds.orEmpty(),
        )
}
