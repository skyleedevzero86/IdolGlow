package com.sleekydz86.idolglow.global.infrastructure.stream

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@Component
class StreamMetrics(
    private val backlogReader: StreamBacklogReader,
    private val meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val counts: Map<StreamKind, AtomicReference<StreamBacklogCounts>> =
        StreamKind.entries.associateWith { AtomicReference(StreamBacklogCounts(0, null, 0)) }
    private val relayFailing = ConcurrentHashMap<StreamKind, AtomicInteger>()

    init {
        StreamKind.entries.forEach(::registerGauges)
    }

    @Scheduled(
        initialDelayString = "\${app.stream.metrics.initial-delay-ms:10000}",
        fixedDelayString = "\${app.stream.metrics.refresh-ms:30000}",
    )
    fun refresh() {
        StreamKind.entries.forEach { kind ->
            runCatching { backlogReader.counts(kind) }
                .onSuccess { counts.getValue(kind).set(it) }
                .onFailure { log.warn("이벤트 흐름 적체 지표 갱신에 실패해 직전 값을 유지합니다. stream={}", kind.tag, it) }
        }
    }

    fun current(kind: StreamKind): StreamBacklogCounts = counts.getValue(kind).get()

    fun attachRelay(kind: StreamKind) {
        relayFailing.computeIfAbsent(kind) { kindKey ->
            AtomicInteger().also { value ->
                Gauge
                    .builder(RELAY_FAILING, value) { it.get().toDouble() }
                    .description("마지막 Kafka 발행 시도가 실패했으면 1, 성공했거나 아직 시도가 없으면 0")
                    .tag(STREAM_TAG, kindKey.tag)
                    .strongReference(true)
                    .register(meterRegistry)
            }
        }
    }

    fun published(
        kind: StreamKind,
        success: Boolean,
    ) {
        meterRegistry.counter(PUBLISH, STREAM_TAG, kind.tag, RESULT_TAG, outcome(success)).increment()
        relayFailing[kind]?.set(if (success) 0 else 1)
    }

    fun reprocessed(
        kind: StreamKind,
        success: Boolean,
    ) {
        meterRegistry.counter(REPROCESS, STREAM_TAG, kind.tag, RESULT_TAG, outcome(success)).increment()
    }

    fun consumed(
        consumer: String,
        duplicate: Boolean,
    ) {
        val result = if (duplicate) "duplicate" else "first"
        meterRegistry.counter(CONSUME, "consumer", consumer, RESULT_TAG, result).increment()
    }

    private fun registerGauges(kind: StreamKind) {
        val enabled = if (backlogReader.enabled(kind)) 1.0 else 0.0
        gauge(ENABLED, kind, "중계가 켜져 있으면 1, 꺼져 있으면 0") { enabled }
        gauge(UNSENT, kind, "Kafka 로 아직 보내지 않은 이벤트 수") { current(kind).unsent.toDouble() }
        gauge(OLDEST_UNSENT_SECONDS, kind, "가장 오래된 미전송 이벤트가 쌓인 뒤 지난 초, 없으면 0") { oldestAge(kind) }
        gauge(DEAD_LETTER_PENDING, kind, "다시 처리하지 않은 실패 이벤트 수") { current(kind).pendingDeadLetters.toDouble() }
    }

    private fun gauge(
        name: String,
        kind: StreamKind,
        description: String,
        value: () -> Double,
    ) {
        Gauge
            .builder(name) { value() }
            .description(description)
            .tag(STREAM_TAG, kind.tag)
            .strongReference(true)
            .register(meterRegistry)
    }

    private fun oldestAge(kind: StreamKind): Double {
        val oldest = current(kind).oldestUnsentAt ?: return 0.0
        return Duration.between(oldest, LocalDateTime.now()).seconds.coerceAtLeast(0).toDouble()
    }

    private fun outcome(success: Boolean): String = if (success) "success" else "failure"

    companion object {
        const val ENABLED: String = "idolglow.stream.enabled"
        const val UNSENT: String = "idolglow.stream.outbox.unsent"
        const val OLDEST_UNSENT_SECONDS: String = "idolglow.stream.outbox.oldest.unsent.seconds"
        const val DEAD_LETTER_PENDING: String = "idolglow.stream.dead.letter.pending"
        const val RELAY_FAILING: String = "idolglow.stream.relay.failing"
        const val PUBLISH: String = "idolglow.stream.publish"
        const val REPROCESS: String = "idolglow.stream.reprocess"
        const val CONSUME: String = "idolglow.stream.consume"
        private const val STREAM_TAG: String = "stream"
        private const val RESULT_TAG: String = "result"
    }
}
