package com.sleekydz86.idolglow.payment.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDate
import java.time.LocalDateTime

@Entity
@Table(
    name = "toss_billing_subscriptions",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_toss_billing_subscriptions_user_plan", columnNames = ["user_id", "plan_code"]),
    ],
)
class TossBillingSubscription(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "billing_method_id", nullable = false)
    var billingMethod: TossBillingMethod,
    @Column(name = "plan_code", nullable = false, length = 50)
    val planCode: String = "MONTHLY",
    @Column(name = "order_name", nullable = false, length = 200)
    var orderName: String,
    @Column(nullable = false)
    var amount: Long,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    var status: TossBillingSubscriptionStatus = TossBillingSubscriptionStatus.ACTIVE,
    @Column(name = "next_billing_at")
    var nextBillingAt: LocalDateTime? = null,
    @Column(name = "last_charged_at")
    var lastChargedAt: LocalDateTime? = null,
    @Column(name = "fail_count", nullable = false)
    var failCount: Int = 0,
    @Column(name = "retry_at")
    var retryAt: LocalDateTime? = null,
    @Column(name = "ends_at")
    var endsAt: LocalDateTime? = null,
    @Column(name = "cycle_months", nullable = false)
    var cycleMonths: Int = BillingCycle.MONTHLY.months,
    @Column(name = "auto_renew", nullable = false)
    var autoRenew: Boolean = true,
    @Column(name = "credit_amount", nullable = false)
    var creditAmount: Long = 0L,
    @Column(name = "cancel_requested_at")
    var cancelRequestedAt: LocalDateTime? = null,
    @Column(name = "awaiting_first_charge", nullable = false)
    var awaitingFirstCharge: Boolean = false,
) : BaseEntity() {
    fun markCharged(now: LocalDateTime = LocalDateTime.now()) {
        val billedPeriodStart = nextBillingAt ?: now
        lastChargedAt = now
        nextBillingAt = billedPeriodStart.plusMonths(cycleMonths.toLong())
        failCount = 0
        retryAt = null
        awaitingFirstCharge = false
        if (status != TossBillingSubscriptionStatus.CANCEL_SCHEDULED) {
            status = TossBillingSubscriptionStatus.ACTIVE
        }
        if (!autoRenew && status == TossBillingSubscriptionStatus.ACTIVE) {
            status = TossBillingSubscriptionStatus.CANCEL_SCHEDULED
            endsAt = nextBillingAt
        }
    }

    fun markChargeFailed(now: LocalDateTime = LocalDateTime.now()) {
        failCount += 1
        when {
            awaitingFirstCharge -> {
                status = TossBillingSubscriptionStatus.PAUSED
                retryAt = null
            }
            failCount == 1 -> retryAt = now.plusDays(1)
            failCount == 2 -> retryAt = now.plusDays(2)
            else -> {
                status = TossBillingSubscriptionStatus.PAUSED
                retryAt = null
            }
        }
    }

    fun scheduleCancel(now: LocalDateTime = LocalDateTime.now()) {
        require(canScheduleCancel()) {
            "해지 예약은 ACTIVE/PAUSED 상태에서만 가능합니다. status=$status"
        }
        status = TossBillingSubscriptionStatus.CANCEL_SCHEDULED
        endsAt = nextBillingAt ?: now
        retryAt = null
        autoRenew = false
        cancelRequestedAt = now
    }

    fun withdrawCancel(now: LocalDateTime = LocalDateTime.now()) {
        require(status == TossBillingSubscriptionStatus.CANCEL_SCHEDULED) {
            "해지 철회는 CANCEL_SCHEDULED 상태에서만 가능합니다. status=$status"
        }
        val end = endsAt
        require(end == null || !now.isAfter(end)) {
            "이용 기간이 끝나 해지를 철회할 수 없습니다. endsAt=$end"
        }
        status = TossBillingSubscriptionStatus.ACTIVE
        endsAt = null
        autoRenew = true
    }

    fun finalizeCanceledIfEnded(now: LocalDateTime = LocalDateTime.now()) {
        if (status == TossBillingSubscriptionStatus.CANCEL_SCHEDULED) {
            val end = endsAt
            if (end != null && now.isAfter(end)) {
                status = TossBillingSubscriptionStatus.CANCELED
                nextBillingAt = null
                retryAt = null
            }
        }
    }

    fun isMembershipActive(at: LocalDateTime = LocalDateTime.now()): Boolean {
        finalizeCanceledIfEnded(at)
        if (awaitingFirstCharge) {
            return false
        }
        return when (status) {
            TossBillingSubscriptionStatus.ACTIVE -> true
            TossBillingSubscriptionStatus.CANCEL_SCHEDULED -> {
                val end = endsAt
                end != null && !at.isAfter(end)
            }
            TossBillingSubscriptionStatus.PAUSED,
            TossBillingSubscriptionStatus.CANCELED,
            -> false
        }
    }

    fun addCredit(amount: Long) {
        require(amount >= 0) { "적립금은 0 이상만 더할 수 있습니다. amount=$amount" }
        creditAmount += amount
    }

    fun useCredit(amount: Long) {
        require(amount in 0..creditAmount) {
            "적립금보다 많이 쓸 수 없습니다. amount=$amount creditAmount=$creditAmount"
        }
        creditAmount -= amount
    }

    fun planChangeBlock(
        targetCycleMonths: Int,
        today: LocalDate,
    ): PlanChangeBlock? {
        val end = nextBillingAt
        return when {
            status != TossBillingSubscriptionStatus.ACTIVE || !autoRenew -> PlanChangeBlock.NOT_ACTIVE
            failCount > 0 -> PlanChangeBlock.HAS_FAILURE
            awaitingFirstCharge || lastChargedAt == null || end == null -> PlanChangeBlock.NOT_CHARGED_YET
            targetCycleMonths == cycleMonths -> PlanChangeBlock.SAME_CYCLE
            BillingPlanChangeCalculator.remainingDays(today, end.toLocalDate()) < 1 -> PlanChangeBlock.TOO_CLOSE
            else -> null
        }
    }

    fun changePlan(
        cycle: BillingCycle,
        newOrderName: String,
        now: LocalDateTime,
        charged: Boolean,
    ) {
        cycleMonths = cycle.months
        amount = cycle.amount
        orderName = newOrderName
        nextBillingAt = now.plusMonths(cycle.months.toLong())
        if (charged) {
            lastChargedAt = now
        }
    }

    fun cancelImmediately(now: LocalDateTime) {
        if (status != TossBillingSubscriptionStatus.CANCEL_SCHEDULED || cancelRequestedAt == null) {
            cancelRequestedAt = now
        }
        status = TossBillingSubscriptionStatus.CANCELED
        nextBillingAt = null
        retryAt = null
        endsAt = null
        autoRenew = false
    }
}
