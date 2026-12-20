package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveOutboxPort
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamKind
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

@Component
@ConditionalOnProperty(prefix = "app.archive.stream", name = ["enabled"], havingValue = "true")
class ArchiveOutboxRelay(
    private val archiveOutboxPort: ArchiveOutboxPort,
    private val archiveOutboxTxService: ArchiveOutboxTxService,
    private val archiveMetaProjectionService: ArchiveMetaProjectionService,
    private val kafkaTemplate: KafkaTemplate<String, String>,
    private val streamMetrics: StreamMetrics,
    private val properties: ArchiveStreamProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    init {
        streamMetrics.attachRelay(StreamKind.ARCHIVE)
    }

    @Scheduled(fixedDelayString = "\${app.archive.stream.relay-interval-ms:1000}")
    @SchedulerLock(name = "archiveOutboxRelay", lockAtMostFor = "PT2M")
    fun relayScheduled() {
        relayOnce()
    }

    fun relayOnce(): Int {
        var sent = 0
        for (row in archiveOutboxPort.findUnsent(properties.relayBatchSize)) {
            val delivered =
                runCatching {
                    kafkaTemplate
                        .send(properties.topic, row.messageKey(), row.payload)
                        .get(properties.sendTimeoutSeconds, TimeUnit.SECONDS)
                }
            streamMetrics.published(StreamKind.ARCHIVE, delivered.isSuccess)
            if (delivered.isFailure) {
                log.warn(
                    "아카이브 변경을 보내지 못했습니다. 다음 주기에 다시 보냅니다. outboxId={} target={}",
                    row.id,
                    row.messageKey(),
                    delivered.exceptionOrNull(),
                )
                break
            }
            archiveOutboxTxService.markSent(row.id)
            sent += 1
        }
        return sent
    }

    @Scheduled(cron = "\${app.archive.stream.cleanup-cron:0 40 4 * * *}", zone = "Asia/Seoul")
    @SchedulerLock(name = "archiveOutboxCleanup", lockAtMostFor = "PT10M")
    fun cleanup() {
        val deleted = archiveOutboxPort.deleteSentBefore(LocalDateTime.now().minusDays(properties.retentionDays))
        log.info("보낸 아카이브 변경 기록 정리. deleted={} retentionDays={}", deleted, properties.retentionDays)
        purgeDeletedMarks()
    }

    fun purgeDeletedMarks(): Int {
        val days = properties.deletedMarkRetentionDays
        val purged = archiveMetaProjectionService.purgeDeletedBefore(LocalDateTime.now().minusDays(days))
        log.info("삭제 표시가 오래된 아카이브 조회용 메타 정리. purged={} retentionDays={}", purged, days)
        return purged
    }
}
