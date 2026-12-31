package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicReference

data class ArchivePlaceDrift(
    val count: Int = 0,
    val oldestSeconds: Long = 0,
)

@Component
class ArchivePlaceReadMetrics(
    private val meterRegistry: MeterRegistry,
) {
    private val drifts: Map<ArchiveGuidePlaceKind, AtomicReference<ArchivePlaceDrift>> =
        ArchiveGuidePlaceKind.entries.associateWith { AtomicReference(ArchivePlaceDrift()) }

    init {
        drifts.forEach { (kind, drift) ->
            gauge(DRIFT_COUNT, "조회용 데이터가 원본과 다른 장소 수", kind) { drift.get().count.toDouble() }
            gauge(DRIFT_SECONDS, "가장 오래 다른 장소가 지난 초", kind) { drift.get().oldestSeconds.toDouble() }
        }
    }

    fun served(
        kind: ArchiveGuidePlaceKind,
        source: String,
    ) {
        meterRegistry.counter(READ, KIND_TAG, kind.name, "source", source, REASON_TAG, "none").increment()
    }

    fun fellBack(
        kind: ArchiveGuidePlaceKind,
        reason: String,
    ) {
        meterRegistry.counter(READ, KIND_TAG, kind.name, "source", FALLBACK, REASON_TAG, reason).increment()
    }

    fun readFailures(kind: ArchiveGuidePlaceKind): Double =
        meterRegistry.counter(READ, KIND_TAG, kind.name, "source", FALLBACK, REASON_TAG, ERROR).count()

    fun updateDrift(
        kind: ArchiveGuidePlaceKind,
        drift: ArchivePlaceDrift,
    ) {
        drifts.getValue(kind).set(drift)
    }

    fun drift(kind: ArchiveGuidePlaceKind): ArchivePlaceDrift = drifts.getValue(kind).get()

    private fun gauge(
        name: String,
        description: String,
        kind: ArchiveGuidePlaceKind,
        value: () -> Double,
    ) {
        Gauge
            .builder(name) { value() }
            .description(description)
            .tag(KIND_TAG, kind.name)
            .strongReference(true)
            .register(meterRegistry)
    }

    companion object {
        const val READ: String = "idolglow.archive.place.read"
        const val DRIFT_COUNT: String = "idolglow.archive.place.drift"
        const val DRIFT_SECONDS: String = "idolglow.archive.place.drift.seconds"
        const val ORIGINAL: String = "original"
        const val PROJECTION: String = "projection"
        const val FALLBACK: String = "fallback"
        const val ERROR: String = "ERROR"
        private const val KIND_TAG = "kind"
        private const val REASON_TAG = "reason"
    }
}
