package com.sleekydz86.idolglow.global.infrastructure.stream

import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.dao.DataAccessResourceFailureException
import java.time.LocalDateTime

@DisplayName("이벤트 흐름 운영 지표")
class StreamMetricsTest {
    private val reader = mockk<StreamBacklogReader>()
    private val registry = SimpleMeterRegistry()

    @DisplayName("갱신하면 흐름별 미전송 수·가장 오래된 미전송 경과 초·미처리 실패 수·켜짐 여부를 지표로 낸다")
    @Test
    fun refreshPublishesBacklogGauges() {
        // given
        every { reader.enabled(StreamKind.EVENT) } returns true
        every { reader.enabled(StreamKind.ARCHIVE) } returns false
        every { reader.counts(StreamKind.EVENT) } returns
            StreamBacklogCounts(645, LocalDateTime.now().minusSeconds(AGE_SECONDS), 434)
        every { reader.counts(StreamKind.ARCHIVE) } returns StreamBacklogCounts(0, null, 0)
        val metrics = StreamMetrics(reader, registry)

        // when
        metrics.refresh()

        // then
        assertEquals(645.0, gauge(StreamMetrics.UNSENT, "event"))
        assertEquals(434.0, gauge(StreamMetrics.DEAD_LETTER_PENDING, "event"))
        assertTrue(gauge(StreamMetrics.OLDEST_UNSENT_SECONDS, "event") in AGE_SECONDS.toDouble()..AGE_SECONDS + 60.0)
        assertEquals(1.0, gauge(StreamMetrics.ENABLED, "event"))
        assertEquals(0.0, gauge(StreamMetrics.ENABLED, "archive"))
        assertEquals(0.0, gauge(StreamMetrics.OLDEST_UNSENT_SECONDS, "archive"))
    }

    @DisplayName("DB 를 읽지 못하면 직전 값을 유지한다")
    @Test
    fun failedRefreshKeepsPreviousValues() {
        // given
        every { reader.enabled(any()) } returns true
        every { reader.counts(any()) } returns StreamBacklogCounts(5, null, 2)
        val metrics = StreamMetrics(reader, registry)
        metrics.refresh()
        every { reader.counts(any()) } throws DataAccessResourceFailureException("연결 끊김")

        // when
        metrics.refresh()

        // then
        assertEquals(5.0, gauge(StreamMetrics.UNSENT, "event"))
        assertEquals(2.0, gauge(StreamMetrics.DEAD_LETTER_PENDING, "archive"))
    }

    @DisplayName("중계가 붙어야 발행 실패 지표가 생기고 마지막 발행이 실패면 1 성공이면 0 이며 결과별로 센다")
    @Test
    fun relayFailingFollowsLastPublish() {
        // given
        every { reader.enabled(any()) } returns true
        val metrics = StreamMetrics(reader, registry)
        val before = registry.find(StreamMetrics.RELAY_FAILING).tag("stream", "event").gauge()
        metrics.attachRelay(StreamKind.EVENT)

        // when
        val attached = gauge(StreamMetrics.RELAY_FAILING, "event")
        metrics.published(StreamKind.EVENT, success = false)
        val afterFailure = gauge(StreamMetrics.RELAY_FAILING, "event")
        metrics.published(StreamKind.EVENT, success = true)
        val afterSuccess = gauge(StreamMetrics.RELAY_FAILING, "event")

        // then
        assertNull(before)
        assertEquals(0.0, attached)
        assertEquals(1.0, afterFailure)
        assertEquals(0.0, afterSuccess)
        assertEquals(1.0, counter(StreamMetrics.PUBLISH, "stream", "event", "failure"))
        assertEquals(1.0, counter(StreamMetrics.PUBLISH, "stream", "event", "success"))
        assertNull(registry.find(StreamMetrics.RELAY_FAILING).tag("stream", "archive").gauge())
    }

    private fun gauge(
        name: String,
        stream: String,
    ): Double =
        registry
            .get(name)
            .tag("stream", stream)
            .gauge()
            .value()

    private fun counter(
        name: String,
        tag: String,
        value: String,
        result: String,
    ): Double =
        registry
            .get(name)
            .tag(tag, value)
            .tag("result", result)
            .counter()
            .count()

    companion object {
        private const val AGE_SECONDS: Long = 120
    }
}
