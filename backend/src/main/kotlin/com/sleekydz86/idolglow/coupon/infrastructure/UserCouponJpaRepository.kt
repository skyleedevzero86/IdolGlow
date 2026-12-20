package com.sleekydz86.idolglow.coupon.infrastructure

import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.domain.UserCouponStatus
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface UserCouponJpaRepository : JpaRepository<UserCoupon, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select uc from UserCoupon uc join fetch uc.coupon where uc.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): UserCoupon?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select uc from UserCoupon uc join fetch uc.coupon where uc.reservationId = :reservationId")
    fun findByReservationIdForUpdate(
        @Param("reservationId") reservationId: Long,
    ): UserCoupon?

    @Query("select count(uc) from UserCoupon uc where uc.coupon.id = :couponId and uc.userId = :userId")
    fun countIssued(
        @Param("couponId") couponId: Long,
        @Param("userId") userId: Long,
    ): Int

    @Query(
        "select uc from UserCoupon uc join fetch uc.coupon where uc.userId = :userId order by uc.id desc",
        countQuery = "select count(uc) from UserCoupon uc where uc.userId = :userId",
    )
    fun findMine(
        @Param("userId") userId: Long,
        pageable: Pageable,
    ): Page<UserCoupon>

    @Query(
        "select uc from UserCoupon uc join fetch uc.coupon where uc.userId = :userId " +
            "and uc.status = com.sleekydz86.idolglow.coupon.domain.UserCouponStatus.AVAILABLE " +
            "and uc.expiresAt > :now order by uc.expiresAt asc, uc.id asc",
    )
    fun findAvailable(
        @Param("userId") userId: Long,
        @Param("now") now: LocalDateTime,
    ): List<UserCoupon>

    @Query(
        "select uc from UserCoupon uc where uc.coupon.id = :couponId order by uc.id desc",
        countQuery = "select count(uc) from UserCoupon uc where uc.coupon.id = :couponId",
    )
    fun findByCoupon(
        @Param("couponId") couponId: Long,
        pageable: Pageable,
    ): Page<UserCoupon>

    @Query(
        "select uc.status, count(uc) from UserCoupon uc where uc.coupon.id = :couponId group by uc.status",
    )
    fun countByStatus(
        @Param("couponId") couponId: Long,
    ): List<Array<Any>>

    @Query(
        "select uc.id from UserCoupon uc where uc.status = :status and " +
            "(uc.expiresAt <= :now or uc.coupon.status = com.sleekydz86.idolglow.coupon.domain.CouponStatus.ENDED) " +
            "order by uc.id",
    )
    fun findExpirableIds(
        @Param("status") status: UserCouponStatus,
        @Param("now") now: LocalDateTime,
        pageable: Pageable,
    ): List<Long>
}
