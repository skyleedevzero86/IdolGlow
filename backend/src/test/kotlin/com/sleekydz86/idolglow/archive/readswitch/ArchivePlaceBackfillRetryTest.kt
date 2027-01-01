package com.sleekydz86.idolglow.archive.readswitch

import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillTargets
import com.sleekydz86.idolglow.archive.application.ArchivePlaceProjectionWriter
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.dao.CannotAcquireLockException
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.dao.DataIntegrityViolationException

@DisplayName("안내 장소 채우기의 다시 시도")
class ArchivePlaceBackfillRetryTest {
    private val targets = mockk<ArchivePlaceBackfillTargets> { every { idsOf(FOOD) } returns listOf(1) }
    private val writer = mockk<ArchivePlaceProjectionWriter>()
    private val service = ArchivePlaceBackfillService(targets, writer)

    @DisplayName("교착이나 중복이 세 번 이어져도 네 번째에 성공하면 채운 것으로 센다")
    @Test
    fun succeedsOnLastRetry() {
        // given
        every { writer.syncFromOriginal(1) } throws CannotAcquireLockException("교착") andThenThrows
            DataIntegrityViolationException("중복") andThenThrows CannotAcquireLockException("교착") andThen true

        // when
        val result = service.backfill("FOOD")

        // then
        assertEquals(1 to emptyList<Long>(), result.changed to result.failedPlaceIds)
        verify(exactly = 4) { writer.syncFromOriginal(1) }
    }

    @DisplayName("네 번 모두 교착이면 더 시도하지 않고 실패 목록에 남긴다")
    @Test
    fun stopsAfterThreeRetries() {
        // given
        every { writer.syncFromOriginal(1) } throws CannotAcquireLockException("교착")

        // when
        val result = service.backfill("FOOD")

        // then
        assertEquals(0 to listOf(1L), result.changed to result.failedPlaceIds)
        verify(exactly = 4) { writer.syncFromOriginal(1) }
    }

    @DisplayName("교착이나 중복이 아닌 실패는 다시 시도하지 않는다")
    @Test
    fun otherFailuresAreNotRetried() {
        // given
        every { writer.syncFromOriginal(1) } throws DataAccessResourceFailureException("연결 실패")

        // when
        val result = service.backfill("FOOD")

        // then
        assertEquals(listOf(1L), result.failedPlaceIds)
        verify(exactly = 1) { writer.syncFromOriginal(1) }
    }

    companion object {
        private val FOOD = ArchiveGuidePlaceKind.FOOD
    }
}
