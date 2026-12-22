package com.sleekydz86.idolglow.global.infrastructure.storage

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Tags
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Component
class StorageMetrics(
    private val meterRegistry: MeterRegistry,
) {
    private val gauges = ConcurrentHashMap<Pair<String, Tags>, AtomicLong>()

    fun <T> recorded(
        operation: String,
        block: () -> T,
    ): T {
        val outcome = runCatching(block)
        val result = if (outcome.isSuccess) RESULT_SUCCESS else RESULT_FAILURE
        meterRegistry.counter(OPERATION, "operation", operation, "result", result).increment()
        return outcome.getOrThrow()
    }

    fun up(reachable: Boolean) {
        gauge(UP, Tags.empty()).set(if (reachable) 1 else 0)
    }

    fun usage(byPrefix: Map<String, Pair<Long, Long>>) {
        val known = gauges.keys.filter { it.first == OBJECTS }.map { it.second }
        known.forEach { tags ->
            gauge(OBJECTS, tags).set(0)
            gauge(BYTES, tags).set(0)
        }
        byPrefix.forEach { (prefix, usage) ->
            val tags = Tags.of("prefix", prefix)
            gauge(OBJECTS, tags).set(usage.first)
            gauge(BYTES, tags).set(usage.second)
        }
    }

    fun mismatch(
        kind: String,
        count: Int,
    ) {
        gauge(MISMATCH, Tags.of("kind", kind)).set(count.toLong())
    }

    private fun gauge(
        name: String,
        tags: Tags,
    ): AtomicLong =
        gauges.computeIfAbsent(name to tags) {
            AtomicLong(0).also { value ->
                Gauge.builder(name, value) { it.get().toDouble() }.tags(tags).register(meterRegistry)
            }
        }

    companion object {
        const val OPERATION: String = "idolglow.storage.operation"
        const val UP: String = "idolglow.storage.up"
        const val OBJECTS: String = "idolglow.storage.objects"
        const val BYTES: String = "idolglow.storage.bytes"
        const val MISMATCH: String = "idolglow.storage.reconcile.mismatch"
        const val RESULT_SUCCESS: String = "success"
        const val RESULT_FAILURE: String = "failure"
        const val UPLOAD: String = "upload"
        const val DOWNLOAD: String = "download"
        const val DELETE: String = "delete"
    }
}
