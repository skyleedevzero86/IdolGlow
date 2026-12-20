package com.sleekydz86.idolglow.coupon.adapter.graphql

import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.coupon.application.CouponMemberService
import com.sleekydz86.idolglow.coupon.application.dto.ClaimableCouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponPreviewResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCouponPreviewService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller

@Controller
class MyCouponGraphQlController(
    private val couponMemberService: CouponMemberService,
    private val couponIssueService: CouponIssueService,
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val reservationCouponPreviewService: ReservationCouponPreviewService,
) {
    @QueryMapping
    fun reservationCouponPreview(
        @Argument productId: String,
        @Argument quantity: Int?,
    ): CouponPreviewResponse =
        reservationCouponPreviewService.preview(
            idOf(productId),
            authenticatedUserIdResolver.resolveRequired(),
            quantity ?: 1,
        )

    @QueryMapping
    fun myCoupons(
        @Argument page: Int?,
        @Argument size: Int?,
    ): UserCouponPageResponse =
        couponMemberService.mine(
            authenticatedUserIdResolver.resolveRequired(),
            (page ?: 0).coerceAtLeast(0),
            size ?: DEFAULT_SIZE,
        )

    @QueryMapping
    fun claimableCoupons(): List<ClaimableCouponResponse> =
        couponMemberService.claimable(authenticatedUserIdResolver.resolveRequired())

    @MutationMapping
    fun claimCoupon(
        @Argument couponId: String,
    ): UserCouponResponse = couponIssueService.claim(idOf(couponId), authenticatedUserIdResolver.resolveRequired())

    companion object {
        private const val DEFAULT_SIZE = 20
    }
}
