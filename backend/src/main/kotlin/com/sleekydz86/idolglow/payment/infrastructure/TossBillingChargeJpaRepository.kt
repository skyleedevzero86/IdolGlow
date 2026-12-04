package com.sleekydz86.idolglow.payment.infrastructure

import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface TossBillingChargeJpaRepository : JpaRepository<TossBillingCharge, Long> {
    fun findAllByUserIdOrderByIdDesc(userId: Long): List<TossBillingCharge>

    fun findByOrderId(orderId: String): TossBillingCharge?

    fun existsBySubscriptionIdAndStatus(
        subscriptionId: Long,
        status: TossBillingChargeStatus,
    ): Boolean

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TossBillingCharge c where c.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): TossBillingCharge?

    @Query(
        "select c from TossBillingCharge c where c.status = :status and c.updatedAt <= :updatedBefore order by c.id",
    )
    fun findStaleByStatus(
        @Param("status") status: TossBillingChargeStatus,
        @Param("updatedBefore") updatedBefore: LocalDateTime,
        pageable: Pageable,
    ): List<TossBillingCharge>

    fun findAllBySubscriptionIdOrderByIdDesc(subscriptionId: Long): List<TossBillingCharge>
}
