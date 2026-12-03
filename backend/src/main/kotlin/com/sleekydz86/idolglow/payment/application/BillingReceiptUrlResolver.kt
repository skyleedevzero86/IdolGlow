package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.net.URI

@Component
class BillingReceiptUrlResolver(
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun resolve(charge: TossBillingCharge): String? =
        charge
            .takeIf { hasReceiptStatus(it.status) }
            ?.let { receiptUrlOf(it.id, it.rawResponse) }
            ?.takeIf(::isTossHttpsUrl)

    private fun receiptUrlOf(
        chargeId: Long,
        raw: String?,
    ): String? {
        if (raw.isNullOrBlank()) {
            return null
        }
        return try {
            objectMapper
                .readTree(raw)
                .path("receipt")
                .path("url")
                .asText("")
                .takeIf { it.isNotBlank() }
        } catch (error: JacksonException) {
            log.warn("빌링 회차 원본 응답을 읽지 못함 chargeId={}", chargeId, error)
            null
        }
    }

    private fun isTossHttpsUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host?.lowercase().orEmpty()
        return uri?.scheme == "https" && (host == TOSS_HOST || host.endsWith(".$TOSS_HOST"))
    }

    companion object {
        private const val TOSS_HOST = "tosspayments.com"
        private val RECEIPT_STATUSES =
            setOf(TossBillingChargeStatus.DONE, TossBillingChargeStatus.CANCELING, TossBillingChargeStatus.CANCELED)

        fun hasReceiptStatus(status: TossBillingChargeStatus): Boolean = status in RECEIPT_STATUSES
    }
}
