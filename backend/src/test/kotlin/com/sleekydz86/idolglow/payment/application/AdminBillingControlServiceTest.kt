package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.AdminBillingExceptionType
import com.sleekydz86.idolglow.payment.domain.BillingCancelPendingException
import com.sleekydz86.idolglow.payment.domain.BillingChargeCancelBlock
import com.sleekydz86.idolglow.payment.domain.BillingChargeNotCancelableException
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

@DisplayName("관리자 빌링 제어 서비스")
class AdminBillingControlServiceTest {
    private val txService = mockk<AdminBillingControlTxService>()
    private val chargeCancelService = mockk<BillingChargeCancelService>()
    private val adminAuditService = mockk<AdminAuditService>(relaxed = true)
    private val service =
        AdminBillingControlService(
            txService = txService,
            chargeCancelService = chargeCancelService,
            tossBillingService = mockk(),
            planChangeService = mockk(),
            adminAuditService = adminAuditService,
            queryService = mockk(),
        )

    @DisplayName("R8 사전 검사 뒤 다른 요청이 먼저 취소 중으로 바꿨으면 409 상태 충돌이고 기록은 없다")
    @Test
    fun concurrentCancelBecomesConflict() {
        // given
        val now = LocalDateTime.of(2026, 11, 29, 9, 0)
        every { txService.forChargeCancel(10L, 20L, now) } returns AdminBillingTarget(10L, 30L)
        every { chargeCancelService.cancel(30L, 20L, "환불", now) } throws
            BillingChargeNotCancelableException(
                "취소를 처리하고 있는 회차입니다. 잠시 뒤 다시 확인해 주세요.",
                BillingChargeCancelBlock.CANCELING,
            )

        // when
        val error = assertThrows<CustomException> { service.cancelCharge(10L, 20L, "환불", now) }

        // then
        assertEquals(AdminBillingExceptionType.STATE_CONFLICT, error.getExceptionType())
        verify(exactly = 0) { adminAuditService.log(any(), any(), any(), any()) }
    }

    @DisplayName("C3a 토스 취소 결과가 불확실하면 취소 요청 기록을 남기고 결과 확인 중 오류를 그대로 돌려준다")
    @Test
    fun pendingCancelIsAudited() {
        // given
        val now = LocalDateTime.of(2026, 11, 29, 9, 0)
        every { txService.forChargeCancel(10L, 20L, now) } returns AdminBillingTarget(10L, 30L)
        every { chargeCancelService.cancel(30L, 20L, "환불", now) } throws
            BillingCancelPendingException("결제 취소 결과를 확인하고 있습니다. 잠시 뒤 다시 확인해 주세요.")

        // when
        val error = runCatching { service.cancelCharge(10L, 20L, "환불", now) }.exceptionOrNull()

        // then
        assertTrue(error is BillingCancelPendingException, "error=$error")
        verify(exactly = 1) {
            adminAuditService.log(
                AdminBillingControlService.ACTION_CHARGE_CANCEL_REQUESTED,
                AdminBillingControlService.TARGET_TYPE,
                10L,
                "chargeId=20 status=CANCELING reason=환불",
            )
        }
    }
}
