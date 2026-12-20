package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventInterestPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSourceRefPort
import com.sleekydz86.idolglow.eventinfo.domain.ConsumedEvent
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.notification.application.NotificationCommandService
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

@DisplayName("오래된 공연 변경 이벤트의 관심 알림 차단")
class EventInterestAlertFreshnessTest {
    private val consumedEventGuard = mockk<ConsumedEventGuard>()
    private val eventInterestPort = mockk<EventInterestPort>()
    private val eventSourceRefPort = mockk<EventSourceRefPort>()
    private val notificationCommandService = mockk<NotificationCommandService>(relaxed = true)
    private val meterRegistry = SimpleMeterRegistry()
    private val service =
        EventInterestAlertService(
            consumedEventGuard,
            eventInterestPort,
            eventSourceRefPort,
            notificationCommandService,
            meterRegistry,
        ).also { it.clock = Clock.fixed(NOW, ZoneOffset.UTC) }

    @DisplayName("발생한 지 24시간 정각인 이벤트는 알림을 만들고 24시간 1초인 이벤트는 만들지 않고 IGNORED 로 남긴다")
    @ParameterizedTest
    @CsvSource(
        "2026-12-19T12:00:00Z, APPLIED, 1, 0",
        "2026-12-19T11:59:59Z, IGNORED, 0, 1",
        "2026-12-20T21:00:00+09:00, APPLIED, 1, 0",
        "2026-12-19T20:59:59+09:00, IGNORED, 0, 1",
    )
    fun alertOnlyWithinMaxAge(
        occurredAt: String,
        expected: EventMetaApplyResult,
        notifications: Int,
        expiredCount: Double,
    ) {
        // given
        val consumed = firstDelivery()

        // when
        val result = service.handle(message(occurredAt))

        // then
        assertEquals(expected, result)
        assertEquals(expected, consumed.result)
        verify(exactly = notifications) { notificationCommandService.create(USER_ID, any(), any(), any(), any()) }
        assertEquals(expiredCount, meterRegistry.counter(EventInterestAlertService.EXPIRED_METRIC).count())
    }

    @DisplayName("발생 시각이 비었거나 읽을 수 없으면 알림을 만들지 않고 IGNORED 로 남긴다")
    @ParameterizedTest
    @ValueSource(strings = ["", " ", "2026-12-20", "2026-12-20T12:00:00", "어제"])
    fun unreadableOccurredAtIsNotAlerted(occurredAt: String) {
        // given
        val consumed = firstDelivery()

        // when
        val result = service.handle(message(occurredAt))

        // then
        assertEquals(EventMetaApplyResult.IGNORED, result)
        assertEquals(EventMetaApplyResult.IGNORED, consumed.result)
        verify(exactly = 0) { notificationCommandService.create(any(), any(), any(), any(), any()) }
    }

    private fun firstDelivery(): ConsumedEvent {
        val consumed =
            ConsumedEvent(
                consumerName = EventInterestAlertService.CONSUMER,
                eventId = EVENT_ID,
                processedAt = LocalDateTime.of(2026, 12, 20, 21, 0),
            )
        every { consumedEventGuard.firstDelivery(EventInterestAlertService.CONSUMER, EVENT_ID) } returns consumed
        every { eventInterestPort.findUserIdsByGlobalId(GLOBAL_ID) } returns listOf(USER_ID)
        every { eventSourceRefPort.findByGlobalId(GLOBAL_ID) } returns emptyList()
        return consumed
    }

    private fun message(occurredAt: String): EventMetaMessage =
        EventMetaMessage(
            eventId = EVENT_ID,
            eventType = "UPDATED",
            globalId = GLOBAL_ID,
            metaVersion = 2,
            occurredAt = occurredAt,
            changedFields = listOf("venue"),
        )

    companion object {
        private val NOW: Instant = Instant.parse("2026-12-20T12:00:00Z")
        private const val EVENT_ID: String = "e-1"
        private const val GLOBAL_ID: String = "g-1"
        private const val USER_ID: Long = 7L
    }
}
