package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.BillingChargeNotFoundException
import com.sleekydz86.idolglow.payment.domain.isCanceling
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

data class PreparedChargeCancel(
    val chargeId: Long,
    val paymentKey: String,
)

@Service
class BillingChargeCancelTxService(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
) {
    @Transactional
    fun prepare(
        userId: Long,
        chargeId: Long,
        now: LocalDateTime,
    ): PreparedChargeCancel {
        val charge = lockCharge(chargeId)
        if (charge.userId != userId) {
            throw BillingChargeNotFoundException("본인 결제 회차만 취소할 수 있습니다. chargeId=$chargeId")
        }
        charge.subscriptionId?.let(subscriptionRepository::findByIdForUpdate)
        charge.markCanceling(now)
        return PreparedChargeCancel(chargeId = charge.id, paymentKey = charge.paymentKey!!)
    }

    @Transactional
    fun complete(
        chargeId: Long,
        now: LocalDateTime,
        transactionKey: String?,
    ) {
        val charge = lockCharge(chargeId)
        if (!charge.isCanceling()) {
            return
        }
        val subscription = charge.subscriptionId?.let(subscriptionRepository::findByIdForUpdate)
        charge.markCanceled(now, transactionKey)
        subscription?.cancelImmediately(now)
    }

    @Transactional
    fun revert(chargeId: Long) {
        val charge = lockCharge(chargeId)
        if (charge.isCanceling()) {
            charge.revertCanceling()
        }
    }

    private fun lockCharge(chargeId: Long) =
        chargeRepository.findByIdForUpdate(chargeId)
            ?: throw BillingChargeNotFoundException("결제 회차를 찾을 수 없습니다. chargeId=$chargeId")
}
