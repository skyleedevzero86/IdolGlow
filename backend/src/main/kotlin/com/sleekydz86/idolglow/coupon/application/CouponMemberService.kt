package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.application.dto.ClaimableCouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.CouponResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponPageResponse
import com.sleekydz86.idolglow.coupon.application.dto.UserCouponResponse
import com.sleekydz86.idolglow.coupon.infrastructure.CouponJpaRepository
import com.sleekydz86.idolglow.coupon.infrastructure.UserCouponJpaRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class CouponMemberService(
    private val couponJpaRepository: CouponJpaRepository,
    private val userCouponJpaRepository: UserCouponJpaRepository,
) {
    internal var clock: Clock = Clock.systemDefaultZone()

    fun claimable(userId: Long): List<ClaimableCouponResponse> {
        val now = LocalDateTime.now(clock)
        return couponJpaRepository.findClaimable(now).map { coupon ->
            ClaimableCouponResponse(
                coupon = CouponResponse.from(coupon),
                claimedCount = userCouponJpaRepository.countIssued(coupon.id, userId),
                soldOut = coupon.totalLimit?.let { coupon.issuedCount >= it } == true,
            )
        }
    }

    fun mine(
        userId: Long,
        page: Int,
        size: Int,
    ): UserCouponPageResponse {
        val now = LocalDateTime.now(clock)
        val result = userCouponJpaRepository.findMine(userId, PageRequest.of(page, size.coerceIn(1, MAX_PAGE)))
        return UserCouponPageResponse(
            items = result.content.map { UserCouponResponse.from(it, now) },
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }

    companion object {
        private const val MAX_PAGE = 50
    }
}
