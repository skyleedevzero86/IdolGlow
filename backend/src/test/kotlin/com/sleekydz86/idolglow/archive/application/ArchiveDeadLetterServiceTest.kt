package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.transaction.CannotCreateTransactionException
import tools.jackson.databind.ObjectMapper

@DisplayName("아카이브 실패 건 다시 처리")
class ArchiveDeadLetterServiceTest {
    private val archiveDeadLetterPort = mockk<ArchiveDeadLetterPort>()
    private val archiveDeadLetterTxService = mockk<ArchiveDeadLetterTxService>()
    private val objectMapper = mockk<ObjectMapper>()
    private val registry = SimpleMeterRegistry()
    private val service =
        ArchiveDeadLetterService(
            archiveDeadLetterPort,
            archiveDeadLetterTxService,
            objectMapper,
            StreamMetrics(mockk(relaxed = true), registry),
            mockk(),
        )

    @DisplayName("다시 처리 중 트랜잭션을 열지 못하면 ARCHIVE_DEAD_LETTER_REPROCESS_FAILED 로 알린다")
    @Test
    fun transactionFailureIsReportedAsReprocessFailed() {
        // given
        every { archiveDeadLetterTxService.findPendingExternalChange(ID) } returns null
        every { archiveDeadLetterTxService.reprocess(ID) } throws CannotCreateTransactionException("연결을 얻지 못함")

        // when
        val thrown = assertThrows<CustomException> { service.reprocess(ID) }

        // then
        assertEquals(ArchiveExceptionType.DEAD_LETTER_REPROCESS_FAILED, thrown.getExceptionType())
    }

    @DisplayName("실패 건을 읽는 트랜잭션을 열지 못해도 ARCHIVE_DEAD_LETTER_REPROCESS_FAILED 로 알린다")
    @Test
    fun readFailureIsReportedAsReprocessFailed() {
        // given
        every { archiveDeadLetterTxService.findPendingExternalChange(ID) } throws
            CannotCreateTransactionException("연결을 얻지 못함")

        // when
        val thrown = assertThrows<CustomException> { service.reprocess(ID) }

        // then
        assertEquals(ArchiveExceptionType.DEAD_LETTER_REPROCESS_FAILED, thrown.getExceptionType())
    }

    @DisplayName("트랜잭션 오류가 아닌 예외로 다시 처리가 실패해도 실패로 센다")
    @Test
    fun unexpectedErrorCountsAsFailure() {
        // given
        every { archiveDeadLetterTxService.findPendingExternalChange(ID) } returns null
        every { archiveDeadLetterTxService.reprocess(ID) } throws IllegalStateException("처리기 오류")

        // when
        assertThrows<IllegalStateException> { service.reprocess(ID) }

        // then
        val failures = registry.find(StreamMetrics.REPROCESS).tag("result", "failure").counter()?.count() ?: 0.0
        assertEquals(1.0, failures)
    }

    companion object {
        private const val ID = 7L
    }
}
