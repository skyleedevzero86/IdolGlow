package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.AdminBillingExceptionType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingCardRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingChargeRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingPlanChangeRow
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingReceiptResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionDetail
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionRow
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.domain.canScheduleCancel
import com.sleekydz86.idolglow.payment.domain.canWithdrawCancel
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingPlanChangeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.time.LocalDateTime

@Transactional(readOnly = true)
@Service
class AdminBillingQueryService(
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val planChangeRepository: TossBillingPlanChangeJpaRepository,
    private val methodRepository: TossBillingMethodJpaRepository,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun list(
        status: TossBillingSubscriptionStatus?,
        keyword: String?,
        page: Int,
        size: Int,
    ): OffsetPageResult<AdminBillingSubscriptionRow> {
        val request = OffsetPageRequest.of(page, size)
        val found =
            subscriptionRepository.searchForAdmin(
                pattern = containsPattern(keyword),
                statuses = status?.let { listOf(it) } ?: TossBillingSubscriptionStatus.entries,
                pageable = PageRequest.of(request.page, request.size),
            )
        return OffsetPageResult.of(found.content.map(AdminBillingSubscriptionRow::from), request, found.totalElements)
    }

    fun detail(
        subscriptionId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): AdminBillingSubscriptionDetail {
        val source =
            subscriptionRepository.findSourceById(subscriptionId)
                ?: throw CustomException(AdminBillingExceptionType.SUBSCRIPTION_NOT_FOUND)
        val subscription = source.subscription
        return AdminBillingSubscriptionDetail(
            subscription = AdminBillingSubscriptionRow.from(source),
            canScheduleCancel = subscription.canScheduleCancel(),
            canWithdrawCancel = subscription.canWithdrawCancel(now),
            charges =
                chargeRepository
                    .findAllBySubscriptionIdOrderByIdDesc(subscriptionId)
                    .map { AdminBillingChargeRow.from(it, now) },
            planChanges =
                planChangeRepository
                    .findAllBySubscriptionIdOrderByIdDesc(subscriptionId)
                    .map(AdminBillingPlanChangeRow::from),
            cards = methodRepository.findAllByUserIdOrderByIdDesc(subscription.userId).map(AdminBillingCardRow::from),
        )
    }

    fun receipt(
        subscriptionId: Long,
        chargeId: Long,
    ): AdminBillingReceiptResponse {
        val charge =
            chargeRepository.findById(chargeId).orElse(null)?.takeIf { it.subscriptionId == subscriptionId }
                ?: throw CustomException(AdminBillingExceptionType.CHARGE_NOT_FOUND)
        val url =
            charge
                .takeIf { it.status in RECEIPT_STATUSES }
                ?.let { receiptUrlOf(it.id, it.rawResponse) }
                ?.takeIf(::isTossHttpsUrl)
                ?: throw CustomException(AdminBillingExceptionType.RECEIPT_NOT_FOUND)
        return AdminBillingReceiptResponse(url)
    }

    private fun receiptUrlOf(
        chargeId: Long,
        raw: String?,
    ): String? {
        if (raw.isNullOrBlank()) {
            return null
        }
        return try {
            objectMapper.readTree(raw).path("receipt").path("url").asText("").takeIf { it.isNotBlank() }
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

    private fun containsPattern(keyword: String?): String {
        val normalized = keyword?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return "%"
        val escaped =
            normalized
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
        return "%$escaped%"
    }

    companion object {
        private const val TOSS_HOST = "tosspayments.com"
        private val RECEIPT_STATUSES =
            setOf(TossBillingChargeStatus.DONE, TossBillingChargeStatus.CANCELING, TossBillingChargeStatus.CANCELED)
    }
}
