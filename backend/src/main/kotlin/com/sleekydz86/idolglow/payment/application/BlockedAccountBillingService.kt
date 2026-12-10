package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.BlockedAccountBilling
import com.sleekydz86.idolglow.payment.domain.pauseForBlockedAccount
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class BlockedAccountBillingService(
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
) : BlockedAccountBilling {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    override fun pauseAutoRenewal(userId: Long): Boolean {
        val subscription =
            subscriptionRepository.findByUserIdAndPlanCodeForUpdate(userId, TossBillingService.PLAN_MONTHLY)
                ?: return false
        val paused = subscription.pauseForBlockedAccount()
        if (paused) {
            log.info("막힌 계정의 구독 자동 갱신 멈춤 userId={} subscriptionId={}", userId, subscription.id)
        }
        return paused
    }
}
