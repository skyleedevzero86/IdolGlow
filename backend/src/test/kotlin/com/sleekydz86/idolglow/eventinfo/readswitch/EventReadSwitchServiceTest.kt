package com.sleekydz86.idolglow.eventinfo.readswitch

import com.sleekydz86.idolglow.eventinfo.application.EventMetaDifference
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionReconciler
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionSyncService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaReconciliation
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchService
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchTxService
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventReadRouteExceptionType
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.CannotAcquireLockException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.CannotCreateTransactionException

@DisplayName("파트너 공연 읽기 경로 전환의 충돌과 채우기 실패")
class EventReadSwitchServiceTest {
    private val txService: EventReadSwitchTxService = mockk()
    private val reconciler: EventMetaProjectionReconciler = mockk()
    private val syncService: EventMetaProjectionSyncService = mockk()
    private val service = EventReadSwitchService(txService, reconciler, syncService)

    @DisplayName("다른 관리자와 겹쳐 잠금이나 유일 제약에 걸리면 충돌 오류로 알린다")
    @Test
    fun reportsConflict() {
        // given
        val causes = listOf(CannotAcquireLockException("잠금 실패"), DataIntegrityViolationException("중복"))

        // when
        val types =
            causes.map { cause ->
                every { txService.change(any(), any()) } throws cause
                assertThrows<CustomException> { service.change("ORIGINAL", "복귀") }.getExceptionType()
            }

        // then
        assertEquals(List(2) { EventReadRouteExceptionType.CONFLICT }, types)
    }

    @DisplayName("한 공연을 채우다 DB 연결이나 잠금에 실패해도 나머지를 채우고 실패한 번호를 알려 준다")
    @Test
    fun backfillReportsFailedIds() {
        // given
        val ids = listOf("gid-tx", "gid-lock", "gid-ok")
        every { reconciler.reconcile() } returns
            EventMetaReconciliation(ids.size, ids.map { EventMetaDifference(it, "MISSING") }, 0)
        every { syncService.syncFromOriginal("gid-tx") } throws CannotCreateTransactionException("연결 실패")
        every { syncService.syncFromOriginal("gid-lock") } throws CannotAcquireLockException("잠금 실패")
        every { syncService.syncFromOriginal("gid-ok") } returns true

        // when
        val result = service.backfill()

        // then
        assertEquals(listOf("gid-tx", "gid-lock") to 1, result.failedGlobalIds to result.changed)
    }
}
