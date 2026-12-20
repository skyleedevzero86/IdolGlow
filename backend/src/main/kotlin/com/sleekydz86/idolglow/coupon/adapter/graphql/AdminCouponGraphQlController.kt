package com.sleekydz86.idolglow.coupon.adapter.graphql

import com.sleekydz86.idolglow.coupon.application.CouponAdminService
import com.sleekydz86.idolglow.coupon.application.CouponAnomalyResponse
import com.sleekydz86.idolglow.coupon.application.CouponAnomalyService
import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.coupon.application.dto.CouponBulkIssueResult
import com.sleekydz86.idolglow.coupon.application.dto.CouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.payment.application.CouponReconcileResult
import com.sleekydz86.idolglow.payment.application.CouponReconcileScheduler
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller
import java.time.LocalDateTime

data class CouponStatusCount(
    val status: String,
    val count: Long,
)

data class CouponUsageView(
    val coupon: CouponResponse,
    val counts: List<CouponStatusCount>,
)

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminCouponGraphQlController(
    private val couponAdminService: CouponAdminService,
    private val couponIssueService: CouponIssueService,
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val couponAnomalyService: CouponAnomalyService,
    private val couponReconcileScheduler: CouponReconcileScheduler,
    private val adminAuditService: AdminAuditService,
) {
    @QueryMapping
    fun adminCouponAnomalies(): CouponAnomalyResponse = couponAnomalyService.list()

    @MutationMapping
    fun reconcileCoupons(): CouponReconcileResult {
        val result = couponReconcileScheduler.reconcile(LocalDateTime.now())
        adminAuditService.log("COUPON_RECONCILE", "COUPON", null, result.toString())
        return result
    }

    @QueryMapping
    fun adminCoupons(
        @Argument status: String?,
        @Argument keyword: String?,
        @Argument page: Int?,
        @Argument size: Int?,
    ): CouponPageResponse =
        couponAdminService.list(
            status?.let(::couponStatusOf),
            keyword,
            (page ?: 0).coerceAtLeast(0),
            size ?: DEFAULT_SIZE,
        )

    @QueryMapping
    fun adminCouponUsage(
        @Argument couponId: String,
    ): CouponUsageView {
        val usage = couponAdminService.usage(idOf(couponId))
        return CouponUsageView(
            usage.coupon,
            usage.countsByStatus.map { (status, count) -> CouponStatusCount(status.name, count) },
        )
    }

    @QueryMapping
    fun adminUserCoupons(
        @Argument couponId: String,
        @Argument page: Int?,
        @Argument size: Int?,
    ): UserCouponPageResponse =
        couponAdminService.issued(idOf(couponId), (page ?: 0).coerceAtLeast(0), size ?: DEFAULT_SIZE)

    @MutationMapping
    fun createCoupon(
        @Argument input: CouponGraphQlInput,
    ): CouponResponse = couponAdminService.create(input.toDraft())

    @MutationMapping
    fun updateCoupon(
        @Argument couponId: String,
        @Argument input: CouponGraphQlInput,
    ): CouponResponse = couponAdminService.update(idOf(couponId), input.toDraft())

    @MutationMapping
    fun changeCouponStatus(
        @Argument couponId: String,
        @Argument status: String,
    ): CouponResponse = couponAdminService.changeStatus(idOf(couponId), couponStatusOf(status))

    @MutationMapping
    fun issueCoupon(
        @Argument couponId: String,
        @Argument userIds: List<String>,
    ): CouponBulkIssueResult =
        couponIssueService.issueByAdmin(
            idOf(couponId),
            userIds.map(::idOf),
            authenticatedUserIdResolver.resolveRequired(),
        )

    @MutationMapping
    fun revokeUserCoupon(
        @Argument userCouponId: String,
        @Argument reason: String?,
    ): UserCouponResponse =
        couponAdminService.revoke(idOf(userCouponId), authenticatedUserIdResolver.resolveRequired(), reason)

    companion object {
        private const val DEFAULT_SIZE = 20
    }
}
