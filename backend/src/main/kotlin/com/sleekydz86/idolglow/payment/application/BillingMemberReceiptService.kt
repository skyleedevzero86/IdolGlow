package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingReceiptExceptionType
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingReceiptResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Transactional(readOnly = true)
@Service
class BillingMemberReceiptService(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val receiptUrlResolver: BillingReceiptUrlResolver,
) {
    fun receipt(
        userId: Long,
        chargeId: Long,
    ): AdminBillingReceiptResponse {
        val charge =
            chargeRepository.findById(chargeId).orElse(null)?.takeIf { it.userId == userId }
                ?: throw CustomException(BillingReceiptExceptionType.CHARGE_NOT_FOUND)
        val url =
            receiptUrlResolver.resolve(charge)
                ?: throw CustomException(BillingReceiptExceptionType.RECEIPT_NOT_FOUND)
        return AdminBillingReceiptResponse(url)
    }
}
