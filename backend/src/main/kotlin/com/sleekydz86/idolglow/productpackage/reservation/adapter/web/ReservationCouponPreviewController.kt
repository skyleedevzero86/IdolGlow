package com.sleekydz86.idolglow.productpackage.reservation.adapter.web

import com.sleekydz86.idolglow.coupon.application.dto.CouponPreviewResponse
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCouponPreviewService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "예약 쿠폰 미리 보기", description = "예약 전에 쿠폰별 할인액과 결제 금액을 보는 API")
@RestController
@RequestMapping("/products/{productId}/reservations")
class ReservationCouponPreviewController(
    private val reservationCouponPreviewService: ReservationCouponPreviewService,
) {
    @Operation(summary = "쿠폰별 할인 미리 보기. 아무 상태도 바꾸지 않음")
    @GetMapping("/coupon-preview")
    fun preview(
        @LoginUser userId: Long,
        @PathVariable productId: Long,
        @RequestParam(defaultValue = "1") quantity: Int,
    ): CouponPreviewResponse = reservationCouponPreviewService.preview(productId, userId, quantity)
}
