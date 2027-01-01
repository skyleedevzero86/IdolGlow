package com.sleekydz86.idolglow.archive.readswitch

import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceReconciler
import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchService
import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchTxService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceDifference
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReconciliationResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("늦게 반영된 수정을 채우고 다시 전환하기")
class ArchiveReadSwitchCatchUpTest {
    private val tx = mockk<ArchiveReadSwitchTxService>()
    private val reconciler = mockk<ArchivePlaceReconciler>()
    private val backfill = mockk<ArchivePlaceBackfillService>()
    private val service = ArchiveReadSwitchService(tx, reconciler, backfill)

    @DisplayName("계속 수정되면 세 번까지만 채우고 409 로 멈춘다")
    @Test
    fun stopsAfterThreeCatchUps() {
        // given
        every { tx.change(FOOD, PROJECTION, REASON) } throws CustomException(ArchiveExceptionType.READ_SWITCH_MISMATCH)
        every { reconciler.reconcile(FOOD) } returns differences(ArchivePlaceReconciler.VERSION)
        every { backfill.syncAll(listOf(1L)) } returns true

        // when
        val error = assertThrows<CustomException> { service.change("FOOD", "PROJECTION", REASON) }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_MISMATCH, error.getExceptionType())
        verify(exactly = 3) { backfill.syncAll(listOf(1L)) }
        verify(exactly = 4) { tx.change(FOOD, PROJECTION, REASON) }
    }

    @DisplayName("늦은 수정이 아닌 차이는 채우지 않고 바로 409 로 멈춘다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = ["MISSING", "WRONGLY_DELETED", "INVALID_CONTENT", "CONTENT", "NOT_HIDDEN", "NOT_DELETED"],
    )
    fun otherDifferencesAreNotFilled(reason: String) {
        // given
        every { tx.change(FOOD, PROJECTION, REASON) } throws CustomException(ArchiveExceptionType.READ_SWITCH_MISMATCH)
        every { reconciler.reconcile(FOOD) } returns differences(reason)

        // when
        val error = assertThrows<CustomException> { service.change("FOOD", "PROJECTION", REASON) }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_MISMATCH, error.getExceptionType())
        verify(exactly = 0) { backfill.syncAll(any()) }
        verify(exactly = 1) { tx.change(FOOD, PROJECTION, REASON) }
    }

    @DisplayName("차이 목록에 다 담기지 않을 만큼 많으면 채우지 않고 409 로 멈춘다")
    @Test
    fun tooManyDifferencesAreNotFilled() {
        // given
        every { tx.change(FOOD, PROJECTION, REASON) } throws CustomException(ArchiveExceptionType.READ_SWITCH_MISMATCH)
        every { reconciler.reconcile(FOOD) } returns
            differences(ArchivePlaceReconciler.VERSION).copy(different = 101)

        // when
        val error = assertThrows<CustomException> { service.change("FOOD", "PROJECTION", REASON) }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_MISMATCH, error.getExceptionType())
        verify(exactly = 0) { backfill.syncAll(any()) }
    }

    @DisplayName("채우기에 실패하면 다시 전환하지 않고 409 로 멈춘다")
    @Test
    fun failedFillStopsSwitch() {
        // given
        every { tx.change(FOOD, PROJECTION, REASON) } throws CustomException(ArchiveExceptionType.READ_SWITCH_MISMATCH)
        every { reconciler.reconcile(FOOD) } returns differences(ArchivePlaceReconciler.VERSION)
        every { backfill.syncAll(listOf(1L)) } returns false

        // when
        val error = assertThrows<CustomException> { service.change("FOOD", "PROJECTION", REASON) }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_MISMATCH, error.getExceptionType())
        verify(exactly = 1) { tx.change(FOOD, PROJECTION, REASON) }
    }

    @DisplayName("변경 전달이 꺼져 거절되면 채우거나 다시 시도하지 않는다")
    @Test
    fun disabledStreamIsNotRetried() {
        // given
        every { tx.change(FOOD, PROJECTION, REASON) } throws
            CustomException(ArchiveExceptionType.READ_SWITCH_STREAM_DISABLED)

        // when
        val error = assertThrows<CustomException> { service.change("FOOD", "PROJECTION", REASON) }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_STREAM_DISABLED, error.getExceptionType())
        verify(exactly = 0) { reconciler.reconcile(any()) }
        verify(exactly = 1) { tx.change(FOOD, PROJECTION, REASON) }
    }

    private fun differences(reason: String): ArchivePlaceReconciliationResponse =
        ArchivePlaceReconciliationResponse(
            kind = "FOOD",
            originals = 1,
            published = 1,
            same = 0,
            different = 1,
            counts = emptyList(),
            differences = listOf(ArchivePlaceDifference(1, reason, emptyList(), null)),
        )

    companion object {
        private const val REASON = "시험"
        private val FOOD = ArchiveGuidePlaceKind.FOOD
        private val PROJECTION = ArchiveReadSource.PROJECTION
    }
}
