package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaDeadLetterPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaDeadLetter
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataAccessResourceFailureException
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@DisplayName("공연 메타 실패 건 다시 처리 지표")
class EventMetaDeadLetterReprocessMetricTest {
    private val port = mockk<EventMetaDeadLetterPort>()
    private val projection = mockk<EventMetaProjectionService>()
    private val txService = mockk<EventMetaDeadLetterTxService>()
    private val objectMapper = mockk<ObjectMapper>()
    private val registry = SimpleMeterRegistry()
    private val service =
        EventMetaDeadLetterService(
            port,
            projection,
            mockk(),
            mockk(),
            txService,
            objectMapper,
            StreamMetrics(mockk(relaxed = true), registry),
            mockk(),
        )

    @DisplayName("처리기가 예상하지 못한 예외를 던지면 실패로 센다")
    @Test
    fun unexpectedHandlerErrorCountsAsFailure() {
        // given
        pendingDeadLetter()
        every { projection.apply(any()) } throws NullPointerException("스냅샷 없음")

        // when
        assertThrows<NullPointerException> { service.reprocess(ID) }

        // then
        assertEquals(1.0, count("failure"))
        assertEquals(0.0, count("success"))
    }

    @DisplayName("처리 뒤 다시 처리 표시를 남기지 못하면 성공이 아니라 실패로 센다")
    @Test
    fun markFailureCountsAsFailure() {
        // given
        pendingDeadLetter()
        every { projection.apply(any()) } returns EventMetaApplyResult.APPLIED
        every { txService.markReprocessed(ID) } throws DataAccessResourceFailureException("연결 끊김")

        // when
        assertThrows<DataAccessResourceFailureException> { service.reprocess(ID) }

        // then
        assertEquals(1.0, count("failure"))
        assertEquals(0.0, count("success"))
    }

    private fun pendingDeadLetter() {
        val deadLetter =
            EventMetaDeadLetter(
                consumerName = EventMetaProjectionService.CONSUMER,
                eventId = "e-1",
                payload = "{}",
                errorType = "java.lang.IllegalStateException",
                failedAt = LocalDateTime.of(2026, 11, 22, 20, 3),
            )
        every { port.findById(ID) } returns deadLetter
        every { objectMapper.readValue("{}", EventMetaMessage::class.java) } returns EventMetaMessage(eventId = "e-1")
    }

    private fun count(result: String): Double =
        registry
            .find(StreamMetrics.REPROCESS)
            .tag("stream", "event")
            .tag("result", result)
            .counter()
            ?.count() ?: 0.0

    companion object {
        private const val ID = 9L
    }
}
