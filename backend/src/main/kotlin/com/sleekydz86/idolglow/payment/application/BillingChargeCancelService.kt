package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.application.dto.TossBillingChargeResponse
import com.sleekydz86.idolglow.payment.domain.BillingCancelPendingException
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class BillingChargeCancelService(
    private val txService: BillingChargeCancelTxService,
    private val tossPaymentsApiClient: TossPaymentsApiClient,
    private val chargeRepository: TossBillingChargeJpaRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun cancel(
        userId: Long,
        chargeId: Long,
        reason: String?,
        now: LocalDateTime = LocalDateTime.now(),
    ): TossBillingChargeResponse {
        val prepared = txService.prepare(userId, chargeId, now)
        val response =
            tossPaymentsApiClient.cancel(
                paymentKey = prepared.paymentKey,
                cancelReason = reason?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_REASON,
                cancelAmount = null,
                idempotencyKey = "billing-charge-cancel-${prepared.chargeId}",
            )
        applyOutcome(prepared.chargeId, response, now)
        return TossBillingChargeResponse.from(chargeRepository.findById(prepared.chargeId).orElseThrow())
    }

    private fun applyOutcome(
        chargeId: Long,
        response: TossApiResponse,
        now: LocalDateTime,
    ) {
        when (BillingCancelOutcome.of(response)) {
            BillingCancelOutcome.CANCELED -> txService.complete(chargeId, now, cancelTransactionKeyOf(response))
            BillingCancelOutcome.UNKNOWN -> {
                log.warn(
                    "빌링 회차 취소 결과 불확실, 대사로 확인 예정 chargeId={} httpStatus={}",
                    chargeId,
                    response.httpStatus,
                )
                throw BillingCancelPendingException("결제 취소 결과를 확인하고 있습니다. 잠시 뒤 다시 확인해 주세요.")
            }
            BillingCancelOutcome.REJECTED -> {
                txService.revert(chargeId)
                throw IllegalStateException(
                    "결제 취소에 실패했습니다. 잠시 뒤 다시 시도해 주세요. status=${response.httpStatus}",
                )
            }
        }
    }

    private fun cancelTransactionKeyOf(response: TossApiResponse): String? =
        response.json?.let(TossPaymentResponseMapper::cancelTransactionKey)

    companion object {
        private const val DEFAULT_REASON = "고객 요청 취소"
    }
}

enum class BillingCancelOutcome {
    CANCELED,
    REJECTED,
    UNKNOWN,
    ;

    companion object {
        private const val ALREADY_CANCELED = "ALREADY_CANCELED_PAYMENT"

        fun of(response: TossApiResponse): BillingCancelOutcome =
            when {
                response.isSuccess2xx -> CANCELED
                response.isInconclusive -> UNKNOWN
                response.json?.path("code")?.asText("") == ALREADY_CANCELED -> CANCELED
                else -> REJECTED
            }
    }
}
