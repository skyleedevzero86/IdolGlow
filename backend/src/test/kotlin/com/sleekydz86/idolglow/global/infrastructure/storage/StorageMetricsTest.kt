package com.sleekydz86.idolglow.global.infrastructure.storage

import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("파일 저장소 지표")
class StorageMetricsTest {
    private val registry = SimpleMeterRegistry()

    private val metrics = StorageMetrics(registry)

    @DisplayName("작업이 성공하면 성공을, 예외가 나면 실패를 세고 예외는 그대로 던진다")
    @Test
    fun countsSuccessAndFailure() {
        // given
        val boom = IllegalStateException("저장소 연결 끊김")

        // when
        val value = metrics.recorded(StorageMetrics.UPLOAD) { "ok" }
        val thrown =
            assertThrows(IllegalStateException::class.java) {
                metrics.recorded(StorageMetrics.UPLOAD) { throw boom }
            }

        // then
        assertEquals("ok", value)
        assertEquals(boom, thrown)
        assertEquals(1.0, count(StorageMetrics.UPLOAD, StorageMetrics.RESULT_SUCCESS))
        assertEquals(1.0, count(StorageMetrics.UPLOAD, StorageMetrics.RESULT_FAILURE))
    }

    @DisplayName("접두사별 사용량을 다시 계산하면 사라진 접두사는 0 이 된다")
    @Test
    fun vanishedPrefixBecomesZero() {
        // given
        metrics.usage(mapOf("catalog" to (3L to 300L), "uploads" to (1L to 10L)))

        // when
        metrics.usage(mapOf("catalog" to (2L to 200L)))

        // then
        assertEquals(2.0, gauge(StorageMetrics.OBJECTS, "catalog"))
        assertEquals(200.0, gauge(StorageMetrics.BYTES, "catalog"))
        assertEquals(0.0, gauge(StorageMetrics.OBJECTS, "uploads"))
        assertEquals(0.0, gauge(StorageMetrics.BYTES, "uploads"))
    }

    private fun count(
        operation: String,
        result: String,
    ): Double =
        registry
            .get(StorageMetrics.OPERATION)
            .tags("operation", operation, "result", result)
            .counter()
            .count()

    private fun gauge(
        name: String,
        prefix: String,
    ): Double =
        registry
            .get(name)
            .tag("prefix", prefix)
            .gauge()
            .value()
}
