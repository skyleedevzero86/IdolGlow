package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.adapter.web.request.CouponBulkIssueRequest
import com.sleekydz86.idolglow.coupon.adapter.web.request.CouponRevokeRequest
import com.sleekydz86.idolglow.coupon.adapter.web.request.CouponSaveRequest
import com.sleekydz86.idolglow.coupon.adapter.web.request.CouponStatusRequest
import com.sleekydz86.idolglow.coupon.application.CouponAdminService
import com.sleekydz86.idolglow.coupon.application.CouponAnomalyResponse
import com.sleekydz86.idolglow.coupon.application.CouponAnomalyService
import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.coupon.application.dto.CouponBulkIssueResult
import com.sleekydz86.idolglow.coupon.application.dto.CouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponUsageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.payment.application.CouponReconcileResult
import com.sleekydz86.idolglow.payment.application.CouponReconcileScheduler
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDateTime

@Tag(name = "관리자 쿠폰", description = "쿠폰 정의·발급·회수 관리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/coupons")
class AdminCouponController(
    private val couponAdminService: CouponAdminService,
    private val couponIssueService: CouponIssueService,
    private val couponAnomalyService: CouponAnomalyService,
    private val couponReconcileScheduler: CouponReconcileScheduler,
    private val adminAuditService: AdminAuditService,
) {
    @Operation(summary = "쿠폰·결제 불일치와 오래 걸린 사용 예약 목록")
    @GetMapping("/anomalies")
    fun anomalies(): CouponAnomalyResponse = couponAnomalyService.list()

    @Operation(summary = "쿠폰 대조 지금 실행")
    @PostMapping("/anomalies/reconcile")
    fun reconcile(): CouponReconcileResult {
        val result = couponReconcileScheduler.reconcile(LocalDateTime.now())
        adminAuditService.log(ACTION_RECONCILE, TARGET_COUPON, null, result.toString())
        return result
    }

    @Operation(summary = "쿠폰 정의 목록")
    @GetMapping
    fun list(
        @RequestParam(required = false) status: CouponStatus?,
        @RequestParam(required = false) keyword: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): CouponPageResponse = couponAdminService.list(status, keyword, page.coerceAtLeast(0), size)

    @Operation(summary = "쿠폰 정의 만들기")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @RequestBody request: CouponSaveRequest,
    ): CouponResponse = couponAdminService.create(request.toDraft())

    @Operation(summary = "쿠폰 정의 고치기")
    @PutMapping("/{couponId}")
    fun update(
        @PathVariable couponId: Long,
        @RequestBody request: CouponSaveRequest,
    ): CouponResponse = couponAdminService.update(couponId, request.toDraft())

    @Operation(summary = "쿠폰 정의 상태 바꾸기")
    @PatchMapping("/{couponId}/status")
    fun changeStatus(
        @PathVariable couponId: Long,
        @RequestBody request: CouponStatusRequest,
    ): CouponResponse = couponAdminService.changeStatus(couponId, request.status)

    @Operation(summary = "회원 지정 발급")
    @PostMapping("/{couponId}/issues")
    fun issue(
        @LoginUser adminUserId: Long,
        @PathVariable couponId: Long,
        @RequestBody request: CouponBulkIssueRequest,
    ): CouponBulkIssueResult = couponIssueService.issueByAdmin(couponId, request.userIds, adminUserId)

    @Operation(summary = "쿠폰 발급·사용 현황")
    @GetMapping("/{couponId}/usage")
    fun usage(
        @PathVariable couponId: Long,
    ): CouponUsageResponse = couponAdminService.usage(couponId)

    @Operation(summary = "쿠폰의 발급 쿠폰 목록")
    @GetMapping("/{couponId}/user-coupons")
    fun issued(
        @PathVariable couponId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): UserCouponPageResponse = couponAdminService.issued(couponId, page.coerceAtLeast(0), size)

    @Operation(summary = "발급 쿠폰 회수")
    @PostMapping("/user-coupons/{userCouponId}/revoke")
    fun revoke(
        @LoginUser adminUserId: Long,
        @PathVariable userCouponId: Long,
        @RequestBody(required = false) request: CouponRevokeRequest?,
    ): UserCouponResponse = couponAdminService.revoke(userCouponId, adminUserId, request?.reason)

    companion object {
        private const val ACTION_RECONCILE = "COUPON_RECONCILE"
        private const val TARGET_COUPON = "COUPON"
    }
}
