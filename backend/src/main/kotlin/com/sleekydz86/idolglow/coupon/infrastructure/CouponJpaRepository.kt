package com.sleekydz86.idolglow.coupon.infrastructure

import com.sleekydz86.idolglow.coupon.domain.Coupon
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface CouponJpaRepository : JpaRepository<Coupon, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Coupon c where c.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): Coupon?

    @Query("select count(c) > 0 from Coupon c join c.productIds p where p = :productId")
    fun existsTargetProduct(
        @Param("productId") productId: Long,
    ): Boolean

    @Query(
        "select c from Coupon c where (:status is null or c.status = :status) " +
            "and (:keyword = '' or lower(c.name) like lower(concat('%', :keyword, '%'))) order by c.id desc",
    )
    fun search(
        @Param("status") status: CouponStatus?,
        @Param("keyword") keyword: String,
        pageable: Pageable,
    ): Page<Coupon>

    @Query(
        "select c from Coupon c where c.status = com.sleekydz86.idolglow.coupon.domain.CouponStatus.ACTIVE " +
            "and c.issueMode = com.sleekydz86.idolglow.coupon.domain.CouponIssueMode.CLAIM " +
            "and c.issueStartsAt <= :now and c.issueEndsAt > :now order by c.issueEndsAt asc, c.id asc",
    )
    fun findClaimable(
        @Param("now") now: LocalDateTime,
    ): List<Coupon>
}
