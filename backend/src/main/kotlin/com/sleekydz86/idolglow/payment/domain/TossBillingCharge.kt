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
import java.time.LocalDateTime

@Entity
@Table(name = "toss_billing_charges")
class TossBillingCharge(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @Column(name = "subscription_id")
    var subscriptionId: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "billing_method_id", nullable = false)
    var billingMethod: TossBillingMethod,
    @Column(name = "order_id", nullable = false, length = 200)
    val orderId: String,
    @Column(name = "order_name", nullable = false, length = 200)
    val orderName: String,
    @Column(nullable = false)
    val amount: Long,
    @Column(name = "payment_key", length = 200)
    var paymentKey: String? = null,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    var status: TossBillingChargeStatus = TossBillingChargeStatus.PENDING,
    @Column(name = "raw_response", columnDefinition = "TEXT")
    var rawResponse: String? = null,
    @Column(name = "fail_message", length = 500)
    var failMessage: String? = null,
    @Column(name = "approved_at")
    var approvedAt: LocalDateTime? = null,
    @Column(name = "canceled_at")
    var canceledAt: LocalDateTime? = null,
    @Column(name = "cancel_transaction_key", length = 200)
    var cancelTransactionKey: String? = null,
    @Column(name = "credit_used", nullable = false)
    val creditUsed: Long = 0L,
) : BaseEntity() {
    @Column(name = "credit_forfeit", nullable = false)
    var creditForfeit: Long = 0L
        private set

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_review_reason", length = 40)
    var refundReviewReason: BillingRefundReviewReason? = null
        private set

    @Column(name = "refund_review_at")
    var refundReviewAt: LocalDateTime? = null
        private set

    fun markRefundReview(
        reason: BillingRefundReviewReason,
        now: LocalDateTime,
    ) {
        refundReviewReason = reason
        if (refundReviewAt == null) {
            refundReviewAt = now
        }
    }

    fun cancelDeadline(): LocalDateTime? = approvedAt?.takeIf { hasCancelableStatus() }?.plusDays(CANCEL_WINDOW_DAYS)

    fun assertCancelable(now: LocalDateTime) {
        val (block, reason) =
            when {
                isCanceling() -> BillingChargeCancelBlock.CANCELING to "취소를 처리하고 있는 회차입니다. 잠시 뒤 다시 확인해 주세요."
                status == TossBillingChargeStatus.CANCELED ->
                    BillingChargeCancelBlock.ALREADY_CANCELED to "이미 취소된 회차입니다. status=$status"
                !hasCancelableStatus() ->
                    BillingChargeCancelBlock.NOT_DONE to "결제 완료된 회차만 취소할 수 있습니다. status=$status"
                !isWithinCancelWindow(now) ->
                    BillingChargeCancelBlock.EXPIRED to "카드 결제는 결제일로부터 14일이 지나면 취소할 수 없습니다. approvedAt=$approvedAt"
                else -> return
            }
        throw BillingChargeNotCancelableException(reason, block)
    }

    fun markCanceling(
        now: LocalDateTime,
        creditForfeit: Long = 0L,
    ) {
        require(creditForfeit >= 0) { "회수할 적립금은 0 이상이어야 합니다. creditForfeit=$creditForfeit" }
        assertCancelable(now)
        status = TossBillingChargeStatus.CANCELING
        this.creditForfeit = creditForfeit
    }

    fun markCanceled(
        now: LocalDateTime,
        transactionKey: String? = null,
    ) {
        require(isCanceling()) { "취소 중인 회차만 취소를 마칠 수 있습니다. status=$status" }
        status = TossBillingChargeStatus.CANCELED
        canceledAt = now
        cancelTransactionKey = transactionKey
    }

    fun revertCanceling() {
        require(isCanceling()) { "취소 중인 회차만 되돌릴 수 있습니다. status=$status" }
        status = TossBillingChargeStatus.DONE
        creditForfeit = 0L
    }

    fun markDone(
        paymentKey: String?,
        raw: String?,
        approvedAt: LocalDateTime = LocalDateTime.now(),
    ) {
        this.paymentKey = paymentKey
        this.rawResponse = raw
        this.status = TossBillingChargeStatus.DONE
        this.approvedAt = approvedAt
        this.failMessage = null
    }

    fun markFailed(
        message: String?,
        raw: String?,
    ) {
        this.status = TossBillingChargeStatus.FAILED
        this.failMessage = message?.take(BillingLimits.FAIL_MESSAGE_MAX_LENGTH)
        this.rawResponse = raw
    }

    fun clearFailureForRetry() {
        this.status = TossBillingChargeStatus.PENDING
        this.failMessage = null
        this.rawResponse = null
        this.paymentKey = null
        this.approvedAt = null
    }

    companion object {
        const val CANCEL_WINDOW_DAYS = 14L
    }
}
