package com.sleekydz86.idolglow.payment.infrastructure

import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionSource
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface TossBillingSubscriptionJpaRepository : JpaRepository<TossBillingSubscription, Long> {
    fun findByUserIdAndPlanCode(
        userId: Long,
        planCode: String,
    ): TossBillingSubscription?

    fun findByUserIdOrderByIdDesc(userId: Long): List<TossBillingSubscription>

    fun findAllByStatusIn(statuses: Collection<TossBillingSubscriptionStatus>): List<TossBillingSubscription>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        "select s from TossBillingSubscription s join fetch s.billingMethod " +
            "where s.userId = :userId and s.planCode = :planCode",
    )
    fun findByUserIdAndPlanCodeForUpdate(
        @Param("userId") userId: Long,
        @Param("planCode") planCode: String,
    ): TossBillingSubscription?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TossBillingSubscription s join fetch s.billingMethod where s.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): TossBillingSubscription?

    @EntityGraph(attributePaths = ["billingMethod"])
    fun findWithBillingMethodById(id: Long): TossBillingSubscription?

    @Query(
        "select count(s) from TossBillingSubscription s " +
            "where s.cancelRequestedAt >= :from and s.cancelRequestedAt < :until",
    )
    fun countCancelRequestedBetween(
        @Param("from") from: LocalDateTime,
        @Param("until") until: LocalDateTime,
    ): Long

    @Query(
        """
        SELECT s.id FROM TossBillingSubscription s
        WHERE s.status = :active
          AND (
            (s.retryAt IS NOT NULL AND s.retryAt <= :now)
            OR (s.retryAt IS NULL AND s.nextBillingAt IS NOT NULL AND s.nextBillingAt <= :now)
          )
        """,
    )
    fun findDueSubscriptionIds(
        @Param("active") active: TossBillingSubscriptionStatus,
        @Param("now") now: LocalDateTime,
    ): List<Long>

    @Query(
        """
        SELECT s.id FROM TossBillingSubscription s
        WHERE s.status IN :statuses
          AND s.nextBillingAt IS NOT NULL
          AND s.nextBillingAt > :now
          AND s.nextBillingAt <= :until
        """,
    )
    fun findRenewalNoticeTargetIds(
        @Param("statuses") statuses: Collection<TossBillingSubscriptionStatus>,
        @Param("now") now: LocalDateTime,
        @Param("until") until: LocalDateTime,
    ): List<Long>

    @Query(
        value = """
        select new com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionSource(
            s, u.email, u.nickname.value
        )
        from TossBillingSubscription s
        left join User u on u.id = s.userId
        where (
            :pattern = '%'
            or lower(u.email) like :pattern escape '!'
            or lower(u.nickname.value) like :pattern escape '!'
        )
          and s.status in :statuses
        order by s.id desc
        """,
        countQuery = """
        select count(s)
        from TossBillingSubscription s
        left join User u on u.id = s.userId
        where (
            :pattern = '%'
            or lower(u.email) like :pattern escape '!'
            or lower(u.nickname.value) like :pattern escape '!'
        )
          and s.status in :statuses
        """,
    )
    fun searchForAdmin(
        @Param("pattern") pattern: String,
        @Param("statuses") statuses: Collection<TossBillingSubscriptionStatus>,
        pageable: Pageable,
    ): Page<AdminBillingSubscriptionSource>

    @Query(
        """
        select new com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionSource(
            s, u.email, u.nickname.value
        )
        from TossBillingSubscription s
        left join User u on u.id = s.userId
        where s.id = :id
        """,
    )
    fun findSourceById(
        @Param("id") id: Long,
    ): AdminBillingSubscriptionSource?
}
