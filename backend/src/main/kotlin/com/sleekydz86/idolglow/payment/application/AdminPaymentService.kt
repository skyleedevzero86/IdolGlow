package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.application.dto.AdminPaymentChartsResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminPaymentDetailResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminPaymentLogResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminPaymentOverviewResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminPaymentSummaryResponse
import com.sleekydz86.idolglow.payment.application.dto.PaymentMonthlyChartPoint
import com.sleekydz86.idolglow.payment.application.dto.PaymentRefundResponse
import com.sleekydz86.idolglow.payment.application.dto.PaymentStatusChartPoint
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.payment.infrastructure.AdminPaymentQueryRepository
import com.sleekydz86.idolglow.payment.infrastructure.PaymentLogJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.PaymentRefundJpaRepository
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCancelFacade
import org.springframework.context.annotation.Lazy
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Transactional(readOnly = true)
@Service
class AdminPaymentService(
    private val adminPaymentQueryRepository: AdminPaymentQueryRepository,
    private val paymentRefundJpaRepository: PaymentRefundJpaRepository,
    private val paymentLogJpaRepository: PaymentLogJpaRepository,
    private val reservationCancelFacade: ReservationCancelFacade,
    private val paymentViewPolicyService: PaymentViewPolicyService,
    private val paymentDocumentService: PaymentDocumentService,
    private val adminCancelAuditRecorder: AdminCancelAuditRecorder,
    @Lazy private val self: AdminPaymentService,
) {
    fun findPayments(
        status: PaymentStatus?,
        visitDate: LocalDate?,
        productId: Long?,
        size: Int,
    ): List<AdminPaymentSummaryResponse> =
        adminPaymentQueryRepository
            .findPayments(
                status = status,
                visitDate = visitDate,
                productId = productId,
                size = size,
            ).map(AdminPaymentSummaryResponse::from)

    fun overview(
        status: PaymentStatus?,
        visitDate: LocalDate?,
        productId: Long?,
    ): AdminPaymentOverviewResponse {
        val items =
            adminPaymentQueryRepository.findPayments(
                status = status,
                visitDate = visitDate,
                productId = productId,
                size = 5_000,
            )

        val approved = items.filter { it.status in APPROVED_STATUSES }
        val grossAmount = approved.fold(BigDecimal.ZERO) { acc, payment -> acc + payment.amount }
        val refundedAmount = approved.fold(BigDecimal.ZERO) { acc, payment -> acc + payment.cancelAmount }
        val processing = processingSnapshot(items)

        return AdminPaymentOverviewResponse(
            totalCount = items.size.toLong(),
            pendingCount = items.count { it.status == PaymentStatus.PENDING }.toLong(),
            succeededCount = items.count { it.status == PaymentStatus.SUCCEEDED }.toLong(),
            failedCount = items.count { it.status == PaymentStatus.FAILED }.toLong(),
            canceledCount = items.count { it.status == PaymentStatus.CANCELED }.toLong(),
            expiredCount = items.count { it.status == PaymentStatus.EXPIRED }.toLong(),
            refundedCount = items.count { it.status == PaymentStatus.REFUNDED }.toLong(),
            partialCanceledCount = items.count { it.status == PaymentStatus.PARTIAL_CANCELED }.toLong(),
            cancelableCount = items.count(paymentViewPolicyService::canAdminCancel).toLong(),
            processingCount = processing.count,
            processingStaleCount = processing.staleCount,
            grossAmount = grossAmount,
            refundedAmount = refundedAmount,
            netAmount = grossAmount.subtract(refundedAmount),
        )
    }

    fun charts(
        status: PaymentStatus?,
        visitDate: LocalDate?,
        productId: Long?,
    ): AdminPaymentChartsResponse {
        val items =
            adminPaymentQueryRepository.findPayments(
                status = status,
                visitDate = visitDate,
                productId = productId,
                size = 5_000,
            )
        val byStatus =
            items
                .groupBy { it.status.name }
                .toSortedMap()
                .map { (key, list) -> PaymentStatusChartPoint(status = key, count = list.size.toLong()) }

        val byMonth =
            items
                .groupBy { it.reservation.visitDate.withDayOfMonth(1) }
                .toSortedMap()
                .map { (month, list) ->
                    PaymentMonthlyChartPoint(
                        month = month.format(MONTH_FORMAT),
                        totalCount = list.size.toLong(),
                        succeededCount = list.count { it.status == PaymentStatus.SUCCEEDED }.toLong(),
                        failedCount =
                            list
                                .count {
                                    it.status == PaymentStatus.FAILED ||
                                        it.status == PaymentStatus.EXPIRED
                                }.toLong(),
                        canceledCount =
                            list
                                .count {
                                    it.status == PaymentStatus.CANCELED ||
                                        it.status == PaymentStatus.REFUNDED ||
                                        it.status == PaymentStatus.PARTIAL_CANCELED
                                }.toLong(),
                    )
                }

        return AdminPaymentChartsResponse(byStatus = byStatus, byMonth = byMonth)
    }

    fun findPaymentDetail(paymentId: Long): AdminPaymentDetailResponse {
        val payment =
            adminPaymentQueryRepository.findPaymentById(paymentId)
                ?: throw IllegalArgumentException("결제를 찾을 수 없습니다: $paymentId")
        val refunds =
            paymentRefundJpaRepository
                .findAllByPaymentIdOrderByCreatedAtDesc(paymentId)
                .map(PaymentRefundResponse::from)
        val logs =
            paymentLogJpaRepository
                .findAllByPaymentIdOrderByCreatedAtDesc(paymentId)
                .map(AdminPaymentLogResponse::from)
        return AdminPaymentDetailResponse.from(
            payment = payment,
            canCancel = paymentViewPolicyService.canAdminCancel(payment),
            receiptAvailable = paymentViewPolicyService.receiptAvailable(payment),
            refunds = refunds,
            logs = logs,
        )
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun cancelPayment(
        paymentId: Long,
        reason: String? = null,
    ): AdminPaymentDetailResponse {
        val reservationId = reservationCancelFacade.cancelAdminPayment(paymentId, reason)
        adminCancelAuditRecorder.recordPaymentCancel(paymentId, reservationId, reason)
        return self.findPaymentDetail(paymentId)
    }

    fun exportPaymentsXlsx(
        status: PaymentStatus?,
        visitDate: LocalDate?,
        productId: Long?,
    ): ByteArray =
        paymentDocumentService.exportPaymentsXlsx(
            adminPaymentQueryRepository.findPayments(
                status = status,
                visitDate = visitDate,
                productId = productId,
                size = 5_000,
            ),
        )

    fun renderReceiptPdf(paymentId: Long): ByteArray {
        val payment =
            adminPaymentQueryRepository.findPaymentById(paymentId)
                ?: throw IllegalArgumentException("결제를 찾을 수 없습니다: $paymentId")
        require(paymentViewPolicyService.receiptAvailable(payment)) { "영수증을 출력할 수 없는 결제 상태입니다." }
        return paymentDocumentService.buildReceiptPdf(payment, "관리자")
    }

    private fun processingSnapshot(items: List<Payment>): ProcessingSnapshot {
        val cutoff = LocalDateTime.now().minusMinutes(PROCESSING_STALE_MINUTES)
        val processing =
            items.filter {
                it.status == PaymentStatus.CONFIRMING || it.status == PaymentStatus.REFUNDING
            }
        val stale =
            processing.count { payment ->
                val updatedAt = payment.updatedAt
                updatedAt != null && !updatedAt.isAfter(cutoff)
            }
        return ProcessingSnapshot(processing.size.toLong(), stale.toLong())
    }

    companion object {
        private val MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")
        private const val PROCESSING_STALE_MINUTES = 10L
        private val APPROVED_STATUSES =
            setOf(
                PaymentStatus.SUCCEEDED,
                PaymentStatus.REFUNDING,
                PaymentStatus.PARTIAL_CANCELED,
                PaymentStatus.REFUNDED,
            )
    }
}

private data class ProcessingSnapshot(
    val count: Long,
    val staleCount: Long,
)
