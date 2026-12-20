package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.coupon.application.CouponMemberService
import com.sleekydz86.idolglow.coupon.application.dto.ClaimableCouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "내 쿠폰", description = "쿠폰 받기와 내 쿠폰 조회 API")
@RestController
@RequestMapping("/mypage/coupons")
class MyCouponController(
    private val couponMemberService: CouponMemberService,
    private val couponIssueService: CouponIssueService,
) {
    @Operation(summary = "내 쿠폰 목록")
    @GetMapping
    fun mine(
        @LoginUser userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): UserCouponPageResponse = couponMemberService.mine(userId, page.coerceAtLeast(0), size)

    @Operation(summary = "받을 수 있는 쿠폰 목록")
    @GetMapping("/claimable")
    fun claimable(
        @LoginUser userId: Long,
    ): List<ClaimableCouponResponse> = couponMemberService.claimable(userId)

    @Operation(summary = "쿠폰 받기")
    @PostMapping("/{couponId}/claim")
    @ResponseStatus(HttpStatus.CREATED)
    fun claim(
        @LoginUser userId: Long,
        @PathVariable couponId: Long,
    ): UserCouponResponse = couponIssueService.claim(couponId, userId)
}
