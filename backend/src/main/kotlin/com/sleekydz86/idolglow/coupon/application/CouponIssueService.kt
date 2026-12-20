package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.application.dto.CouponBulkIssueResult
import com.sleekydz86.idolglow.coupon.application.dto.CouponIssueSkip
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.coupon.domain.Coupon
import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.infrastructure.CouponJpaRepository
import com.sleekydz86.idolglow.coupon.infrastructure.UserCouponJpaRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.user.user.application.ActiveAccountGuard
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional
class CouponIssueService(
    private val couponJpaRepository: CouponJpaRepository,
    private val userCouponJpaRepository: UserCouponJpaRepository,
    private val couponHistoryRecorder: CouponHistoryRecorder,
    private val activeAccountGuard: ActiveAccountGuard,
    private val userRepository: UserRepository,
    private val meterRegistry: MeterRegistry,
    private val adminAuditService: AdminAuditService,
) {
    internal var clock: Clock = Clock.systemDefaultZone()

    fun claim(
        couponId: Long,
        userId: Long,
    ): UserCouponResponse {
        activeAccountGuard.assertActive(userId)
        val now = LocalDateTime.now(clock)
        val coupon = lockCoupon(couponId)
        try {
            if (!coupon.issuableBy(false, now)) throw CustomException(CouponExceptionType.NOT_ISSUABLE)
            val issued = issueTo(coupon, userId, now, CouponHistoryRecorder.user(userId), byAdmin = false)
            count(OUTCOME_ISSUED)
            return UserCouponResponse.from(issued, now)
        } catch (error: CustomException) {
            count(error.errorCode())
            throw error
        }
    }

    fun issueByAdmin(
        couponId: Long,
        userIds: List<Long>,
        adminUserId: Long,
    ): CouponBulkIssueResult {
        val targets = userIds.distinct()
        if (targets.size !in BULK_RANGE || targets.any { it <= 0 }) throw CustomException(CouponExceptionType.INVALID)
        val now = LocalDateTime.now(clock)
        val coupon = lockCoupon(couponId)
        if (!coupon.issuableBy(true, now)) throw CustomException(CouponExceptionType.NOT_ISSUABLE)
        val skipped = mutableListOf<CouponIssueSkip>()
        var issued = 0
        targets.forEach { userId ->
            val skip = skipReason(coupon, userId)
            if (skip != null) {
                skipped += CouponIssueSkip(userId, skip)
                return@forEach
            }
            issueTo(coupon, userId, now, CouponHistoryRecorder.admin(adminUserId), byAdmin = true)
            issued += 1
        }
        meterRegistry.counter(METRIC_ISSUE, "outcome", OUTCOME_ISSUED).increment(issued.toDouble())
        val detail = "requested=${targets.size} issued=$issued skipped=${skipped.size}"
        adminAuditService.log(CouponAdminService.ACTION_ISSUE, CouponAdminService.TARGET_COUPON, coupon.id, detail)
        return CouponBulkIssueResult(coupon.id, targets.size, issued, skipped)
    }

    private fun skipReason(
        coupon: Coupon,
        userId: Long,
    ): String? =
        when {
            userRepository.findById(userId) == null -> CouponBulkIssueResult.SKIP_USER_NOT_FOUND
            coupon.totalLimit?.let { coupon.issuedCount >= it } == true -> CouponBulkIssueResult.SKIP_SOLD_OUT
            userCouponJpaRepository.countIssued(coupon.id, userId) >= coupon.perUserLimit ->
                CouponBulkIssueResult.SKIP_ISSUE_LIMIT
            else -> null
        }

    private fun issueTo(
        coupon: Coupon,
        userId: Long,
        now: LocalDateTime,
        actor: String,
        byAdmin: Boolean,
    ): UserCoupon {
        val issuedBefore = userCouponJpaRepository.countIssued(coupon.id, userId)
        if (issuedBefore >= coupon.perUserLimit) throw CustomException(CouponExceptionType.ISSUE_LIMIT)
        coupon.issue(now, byAdmin)
        val saved =
            userCouponJpaRepository.save(
                UserCoupon(
                    coupon = coupon,
                    userId = userId,
                    issueSeq = issuedBefore + 1,
                    expiresAt = coupon.expiresAtFor(now),
                ),
            )
        couponHistoryRecorder.record(saved, CouponHistoryEvent.ISSUED, null, CouponEventRef(), actor, now)
        return saved
    }

    private fun lockCoupon(couponId: Long): Coupon =
        couponJpaRepository.findByIdForUpdate(couponId) ?: throw CustomException(CouponExceptionType.NOT_FOUND)

    private fun count(outcome: String) {
        meterRegistry.counter(METRIC_ISSUE, "outcome", outcome).increment()
    }

    private fun CustomException.errorCode(): String = getExceptionType().errorCode

    companion object {
        const val METRIC_ISSUE = "idolglow.coupon.issue"
        const val OUTCOME_ISSUED = "ISSUED"
        val BULK_RANGE = 1..500
    }
}
