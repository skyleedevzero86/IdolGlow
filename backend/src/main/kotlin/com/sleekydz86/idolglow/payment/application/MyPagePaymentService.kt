package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.PaymentStatementExceptionType
import com.sleekydz86.idolglow.payment.application.dto.MyPagePaymentSummaryResponse
import com.sleekydz86.idolglow.payment.infrastructure.AdminPaymentQueryRepository
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCancelFacade
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.springframework.context.annotation.Lazy
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Transactional(readOnly = true)
@Service
class MyPagePaymentService(
    private val adminPaymentQueryRepository: AdminPaymentQueryRepository,
    private val paymentViewPolicyService: PaymentViewPolicyService,
    private val paymentDocumentService: PaymentDocumentService,
    private val reservationCancelFacade: ReservationCancelFacade,
    private val statementXlsxWriter: PaymentStatementXlsxWriter,
    private val userRepository: UserRepository,
    @Lazy private val self: MyPagePaymentService,
) {
    fun exportPaymentsXlsx(userId: Long): ByteArray =
        paymentDocumentService.exportPaymentsXlsx(
            adminPaymentQueryRepository.findPaymentsByUser(userId, MAX_EXPORT_ROWS),
        )

    fun findPayments(
        userId: Long,
        size: Int = 100,
    ): List<MyPagePaymentSummaryResponse> =
        adminPaymentQueryRepository
            .findPaymentsByUser(userId, size.coerceIn(1, 200))
            .map { payment ->
                MyPagePaymentSummaryResponse.from(
                    payment = payment,
                    canCancel = paymentViewPolicyService.canUserCancel(payment),
                    cancelDeadlineAt = paymentViewPolicyService.userCancelDeadline(payment),
                    receiptAvailable = paymentViewPolicyService.receiptAvailable(payment),
                )
            }

    fun findPayment(
        userId: Long,
        paymentId: Long,
    ): MyPagePaymentSummaryResponse {
        val payment =
            adminPaymentQueryRepository.findPaymentByIdAndUserId(paymentId, userId)
                ?: throw IllegalArgumentException("결제를 찾을 수 없습니다: $paymentId")
        return MyPagePaymentSummaryResponse.from(
            payment = payment,
            canCancel = paymentViewPolicyService.canUserCancel(payment),
            cancelDeadlineAt = paymentViewPolicyService.userCancelDeadline(payment),
            receiptAvailable = paymentViewPolicyService.receiptAvailable(payment),
        )
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun cancelPayment(
        userId: Long,
        paymentId: Long,
        reason: String? = null,
    ): MyPagePaymentSummaryResponse {
        reservationCancelFacade.cancelMyPagePayment(userId, paymentId, reason)
        return self.findPayment(userId, paymentId)
    }

    fun renderReceiptPdf(
        userId: Long,
        paymentId: Long,
    ): ByteArray {
        val payment =
            adminPaymentQueryRepository.findPaymentByIdAndUserId(paymentId, userId)
                ?: throw IllegalArgumentException("결제를 찾을 수 없습니다: $paymentId")
        require(paymentViewPolicyService.receiptAvailable(payment)) { "영수증을 출력할 수 없는 결제 상태입니다." }
        return paymentDocumentService.buildReceiptPdf(payment, "사용자")
    }

    fun exportStatementXlsx(
        userId: Long,
        paymentIds: List<Long>,
        acceptLanguage: String?,
    ): ByteArray {
        val lines =
            ownedStatementPayments(userId, paymentIds)
                .filter(paymentViewPolicyService::receiptAvailable)
                .map {
                    PaymentStatementLine(
                        paymentId = it.id,
                        productName = it.reservation.reservationSlot.product.name,
                        amount = it.amount,
                        cancelAmount = it.cancelAmount,
                        approvedOn = it.approvedAt?.toLocalDate(),
                    )
                }
        if (lines.isEmpty()) throw CustomException(PaymentStatementExceptionType.EMPTY)
        return statementXlsxWriter.write(
            PaymentStatementRequest(
                recipientName = userRepository.findById(userId)?.nickname?.value.orEmpty(),
                issuedOn = LocalDate.now(),
                lines = lines,
                texts = PaymentStatementTexts.forAcceptLanguage(acceptLanguage),
            ),
        )
    }

    private fun ownedStatementPayments(
        userId: Long,
        paymentIds: List<Long>,
    ) = paymentIds.distinct().also { ids ->
        if (ids.isEmpty() || ids.size > MAX_STATEMENT_PAYMENTS) {
            throw CustomException(PaymentStatementExceptionType.INVALID_SELECTION)
        }
    }.map { paymentId ->
        adminPaymentQueryRepository.findPaymentByIdAndUserId(paymentId, userId)
            ?: throw CustomException(PaymentStatementExceptionType.PAYMENT_NOT_FOUND)
    }

    companion object {
        private const val MAX_EXPORT_ROWS = 1_000
        const val MAX_STATEMENT_PAYMENTS = 20
    }
}
