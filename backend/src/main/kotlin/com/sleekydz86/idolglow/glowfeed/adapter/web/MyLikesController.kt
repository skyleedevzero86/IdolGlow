package com.sleekydz86.idolglow.glowfeed.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.glowfeed.application.dto.MyLikedItemResult
import com.sleekydz86.idolglow.glowfeed.application.port.`in`.MyLikesQueryUseCase
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "좋아요", description = "트렌드 기사·행사·리뷰·댓글·지역사회 글 공용 좋아요 API")
@RestController
@RequestMapping("/api/likes")
class MyLikesController(
    private val myLikesQueryUseCase: MyLikesQueryUseCase,
) {
    @Operation(
        summary = "내 좋아요 목록",
        description =
            "로그인한 회원이 좋아요한 콘텐츠를 최근에 누른 순서로 100개까지 줍니다. " +
                "지웠거나 숨긴 콘텐츠는 빼고, 끝난 행사는 남깁니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "조회 성공"),
            ApiResponse(responseCode = "401", description = "로그인 필요"),
        ],
    )
    @GetMapping("/me")
    fun findMyLikes(
        @Parameter(hidden = true) @LoginUser userId: Long,
    ): List<MyLikedItemResult> = myLikesQueryUseCase.findMyLikes(userId)
}
