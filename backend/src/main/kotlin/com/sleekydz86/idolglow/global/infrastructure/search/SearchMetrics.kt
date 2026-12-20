package com.sleekydz86.idolglow.global.infrastructure.search

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Component
class SearchMetrics(
    private val meterRegistry: MeterRegistry,
) {
    private val mismatches = ConcurrentHashMap<String, AtomicLong>()

    fun indexed(
        index: String,
        result: String,
    ) {
        meterRegistry.counter(INDEX, "index", index, "result", result).increment()
    }

    fun reindexed(
        index: String,
        mode: String,
        elapsed: Duration,
    ) {
        Timer.builder(REINDEX).tag("index", index).tag("mode", mode).register(meterRegistry).record(elapsed)
    }

    fun mismatch(
        kind: String,
        count: Int,
    ) {
        mismatches
            .computeIfAbsent(kind) { key ->
                AtomicLong(0).also {
                    Gauge
                        .builder(MISMATCH, it) { value -> value.get().toDouble() }
                        .tag("kind", key)
                        .register(meterRegistry)
                }
            }.set(count.toLong())
    }

    companion object {
        const val INDEX: String = "idolglow.search.index"
        const val REINDEX: String = "idolglow.search.reindex"
        const val MISMATCH: String = "idolglow.search.reconcile.mismatch"
        const val RESULT_INDEXED: String = "indexed"
        const val RESULT_STALE: String = "stale"
        const val RESULT_FAILURE: String = "failure"
    }
}
