package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.application.dto.CouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponUsageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.coupon.domain.Coupon
import com.sleekydz86.idolglow.coupon.domain.CouponDraft
import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import com.sleekydz86.idolglow.coupon.domain.UserCouponStatus
import com.sleekydz86.idolglow.coupon.infrastructure.CouponJpaRepository
import com.sleekydz86.idolglow.coupon.infrastructure.UserCouponJpaRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.data.domain.PageRequest
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional
class CouponAdminService(
    private val couponJpaRepository: CouponJpaRepository,
    private val userCouponJpaRepository: UserCouponJpaRepository,
    private val couponHistoryRecorder: CouponHistoryRecorder,
    private val adminAuditService: AdminAuditService,
    private val jdbcTemplate: NamedParameterJdbcTemplate,
) {
    internal var clock: Clock = Clock.systemDefaultZone()

    fun create(draft: CouponDraft): CouponResponse {
        val normalized = draft.normalized()
        requireProductsExist(normalized.productIds)
        val saved = couponJpaRepository.save(Coupon.create(normalized))
        adminAuditService.log(ACTION_CREATE, TARGET_COUPON, saved.id, "name=${saved.name}")
        return CouponResponse.from(saved)
    }

    fun update(
        couponId: Long,
        draft: CouponDraft,
    ): CouponResponse {
        val normalized = draft.normalized()
        val coupon = lockCoupon(couponId)
        if (coupon.status == CouponStatus.ENDED) throw CustomException(CouponExceptionType.STATE_INVALID)
        requireProductsExist(normalized.productIds)
        coupon.update(normalized)
        adminAuditService.log(ACTION_UPDATE, TARGET_COUPON, coupon.id, "issued=${coupon.issuedCount}")
        return CouponResponse.from(coupon)
    }

    fun changeStatus(
        couponId: Long,
        next: CouponStatus,
    ): CouponResponse {
        val coupon = lockCoupon(couponId)
        val before = coupon.status
        coupon.changeStatus(next)
        adminAuditService.log(ACTION_STATUS, TARGET_COUPON, coupon.id, "from=$before to=$next")
        return CouponResponse.from(coupon)
    }

    fun revoke(
        userCouponId: Long,
        adminUserId: Long,
        reason: String?,
    ): UserCouponResponse {
        val now = LocalDateTime.now(clock)
        val userCoupon =
            userCouponJpaRepository.findByIdForUpdate(userCouponId)
                ?: throw CustomException(CouponExceptionType.NOT_FOUND)
        val before = userCoupon.status
        userCoupon.revoke()
        couponHistoryRecorder.record(
            userCoupon,
            CouponHistoryEvent.REVOKED,
            before,
            CouponEventRef(),
            CouponHistoryRecorder.admin(adminUserId),
            now,
            reason,
        )
        adminAuditService.log(ACTION_REVOKE, TARGET_USER_COUPON, userCoupon.id, "couponId=${userCoupon.coupon.id}")
        return UserCouponResponse.from(userCoupon, now)
    }

    @Transactional(readOnly = true)
    fun list(
        status: CouponStatus?,
        keyword: String?,
        page: Int,
        size: Int,
    ): CouponPageResponse {
        val result =
            couponJpaRepository.search(
                status,
                keyword?.trim().orEmpty(),
                PageRequest.of(page, size.coerceIn(1, MAX_PAGE)),
            )
        return CouponPageResponse(
            items = result.content.map(CouponResponse::from),
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }

    @Transactional(readOnly = true)
    fun usage(couponId: Long): CouponUsageResponse {
        val coupon =
            couponJpaRepository.findById(couponId).orElseThrow { CustomException(CouponExceptionType.NOT_FOUND) }
        val counts =
            userCouponJpaRepository
                .countByStatus(couponId)
                .associate { row -> row[0] as UserCouponStatus to (row[1] as Number).toLong() }
        return CouponUsageResponse(
            CouponResponse.from(coupon),
            UserCouponStatus.entries.associateWith { counts[it] ?: 0L },
        )
    }

    @Transactional(readOnly = true)
    fun issued(
        couponId: Long,
        page: Int,
        size: Int,
    ): UserCouponPageResponse {
        val now = LocalDateTime.now(clock)
        val result = userCouponJpaRepository.findByCoupon(couponId, PageRequest.of(page, size.coerceIn(1, MAX_PAGE)))
        return UserCouponPageResponse(
            items = result.content.map { UserCouponResponse.from(it, now) },
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }

    private fun requireProductsExist(productIds: Set<Long>) {
        if (productIds.isEmpty()) return
        val found =
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE id IN (:ids)",
                mapOf("ids" to productIds),
                Int::class.java,
            ) ?: 0
        if (found != productIds.size) throw CustomException(CouponExceptionType.INVALID)
    }

    private fun lockCoupon(couponId: Long): Coupon =
        couponJpaRepository.findByIdForUpdate(couponId) ?: throw CustomException(CouponExceptionType.NOT_FOUND)

    companion object {
        const val ACTION_CREATE = "COUPON_CREATE"
        const val ACTION_UPDATE = "COUPON_UPDATE"
        const val ACTION_STATUS = "COUPON_STATUS"
        const val ACTION_ISSUE = "COUPON_ISSUE"
        const val ACTION_REVOKE = "COUPON_REVOKE"
        const val TARGET_COUPON = "COUPON"
        const val TARGET_USER_COUPON = "USER_COUPON"
        private const val MAX_PAGE = 100
    }
}
