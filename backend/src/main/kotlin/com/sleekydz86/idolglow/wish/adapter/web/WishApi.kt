package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import com.sleekydz86.idolglow.wish.application.dto.WishedProductPagingResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity

@Tag(name = "위시", description = "위시(찜) 관련 API")
interface WishApi {
    @Operation(
        summary = "위시 상태 설정",
        description =
            "위시 상태를 토글합니다. " +
                "이미 위시 리스트에 있는 경우 해제하고, 위시 리스트에 없는 경우 위시로 등록합니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "위시 토글 성공"),
            ApiResponse(responseCode = "404", description = "회원 또는 상품을 찾을 수 없음"),
            ApiResponse(responseCode = "409", description = "WISH_PRODUCT_ENDED 또는 WISH_CONFLICT"),
        ],
    )
    fun toggleWish(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "상품 ID", example = "1")
        productId: Long,
    ): ResponseEntity<WishToggleResponse>

    @Operation(
        summary = "시간 칸 찜 켜고 끄기",
        description = "예약 시간 칸 찜을 켜거나 끕니다. 끝난 시간 칸이나 판매가 끝난 상품의 칸은 새로 찜할 수 없습니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "찜 상태를 바꿈"),
            ApiResponse(responseCode = "401", description = "로그인 필요"),
            ApiResponse(responseCode = "404", description = "예약 시간을 찾을 수 없음"),
            ApiResponse(responseCode = "409", description = "WISH_SLOT_ENDED 또는 WISH_CONFLICT"),
        ],
    )
    fun toggleSlotWish(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "예약 시간 칸 ID", example = "1")
        slotId: Long,
    ): ResponseEntity<WishToggleResponse>

    @Operation(
        summary = "나의 Glow 찜 갤러리",
        description = "상품 찜과 시간 칸 찜을 섞어 최근에 찜한 순서로 쪽 번호 목록을 줍니다. 쪽은 0부터, 크기는 1~50, 기본 12입니다.",
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    fun findWishGallery(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "쪽 번호, 0부터", example = "0")
        page: Int,
        @Parameter(description = "쪽 크기, 1~50", example = "12")
        size: Int,
    ): ResponseEntity<OffsetPageResult<WishGalleryItem>>

    @Operation(
        summary = "상품 찜 상태",
        description = "이 상품의 상품 찜 여부, 찜한 시간 칸 번호, 판매가 끝났는지를 줍니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "조회 성공"),
            ApiResponse(responseCode = "404", description = "상품을 찾을 수 없음"),
        ],
    )
    fun findWishStatus(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "상품 ID", example = "1")
        productId: Long,
    ): ResponseEntity<WishStatusResponse>

    @Operation(
        summary = "위시 상품 목록 조회",
        description = "오프셋 없이 커서(lastWishId) 기반으로 위시 상품 목록을 조회합니다.",
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    fun findWishes(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "마지막 위시 상품 ID(커서). 지정 시 해당 ID보다 작은 상품부터 조회", example = "100")
        lastWishId: Long?,
        @Parameter(description = "페이지 크기. 미지정 시 20으로 설정", example = "20")
        size: Int?,
    ): ResponseEntity<List<WishedProductPagingResponse>>
}
