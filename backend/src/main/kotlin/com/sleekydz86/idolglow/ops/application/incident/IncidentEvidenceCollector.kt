package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklogReader
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamKind
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import com.sleekydz86.idolglow.ops.application.port.OpsDependencyProbe
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class IncidentEvidenceCollector(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
    private val streamBacklogReader: StreamBacklogReader,
    private val meterRegistry: MeterRegistry,
    private val dependencyProbe: OpsDependencyProbe,
    private val masker: EvidenceMasker,
) {
    fun collect(): IncidentEvidence {
        val deadLetters = pendingDeadLetters()
        val now = LocalDateTime.now()
        return IncidentEvidence(now, dbItems(now) + metricItems(now) + probeItems(), deadLetters)
    }

    private fun pendingDeadLetters(): List<IncidentDeadLetterEvidence> =
        archiveDeadLetterPort
            .findRecent(true)
            .filter { !it.isReprocessed() }
            .take(DEAD_LETTER_MAX)
            .map { IncidentDeadLetterEvidence(it.id, it.consumerName, masker.mask(it.errorType), it.failedAt) }

    private fun dbItems(now: LocalDateTime): List<IncidentEvidenceItem> {
        val backlog = streamBacklogReader.backlog(StreamKind.ARCHIVE)
        return listOf(
            IncidentEvidenceItem(
                EvidenceSource.DB,
                "archive.deadLetter.pending",
                backlog.pendingDeadLetters.toString(),
                now,
            ),
            IncidentEvidenceItem(EvidenceSource.DB, "archive.outbox.unsent", backlog.unsent.toString(), now),
            IncidentEvidenceItem(EvidenceSource.DB, "archive.stream.enabled", backlog.enabled.toString(), now),
        )
    }

    private fun metricItems(now: LocalDateTime): List<IncidentEvidenceItem> =
        listOfNotNull(
            gauge(StreamMetrics.DEAD_LETTER_PENDING, StreamKind.ARCHIVE.tag)?.let {
                IncidentEvidenceItem(EvidenceSource.METRIC, StreamMetrics.DEAD_LETTER_PENDING, it, now)
            },
            gauge(StorageMetrics.UP, null)?.let {
                IncidentEvidenceItem(EvidenceSource.METRIC, StorageMetrics.UP, it, now)
            },
        )

    private fun probeItems(): List<IncidentEvidenceItem> {
        val ready = dependencyProbe.searchEngineReady()
        val item =
            IncidentEvidenceItem(EvidenceSource.PROBE, "search.engine.ready", ready.toString(), LocalDateTime.now())
        return listOf(item)
    }

    private fun gauge(
        name: String,
        stream: String?,
    ): String? {
        val search = meterRegistry.find(name)
        val meter = (if (stream == null) search else search.tag(STREAM_TAG, stream)).gauge() ?: return null
        return meter.value().takeIf { it.isFinite() }?.toLong()?.toString()
    }

    companion object {
        const val DEAD_LETTER_MAX: Int = 20
        private const val STREAM_TAG = "stream"
    }
}
