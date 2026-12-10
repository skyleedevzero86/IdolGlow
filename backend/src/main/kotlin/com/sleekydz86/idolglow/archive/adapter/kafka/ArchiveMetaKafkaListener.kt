package com.sleekydz86.idolglow.archive.adapter.kafka

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveStreamTopicConfig
import com.sleekydz86.idolglow.global.config.KafkaOffsets
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.KafkaHeaders
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

@Component
@ConditionalOnProperty(prefix = "app.archive.stream", name = ["enabled"], havingValue = "true")
class ArchiveMetaKafkaListener(
    private val objectMapper: ObjectMapper,
    private val archiveMetaProjectionService: ArchiveMetaProjectionService,
    private val archiveDeadLetterService: ArchiveDeadLetterService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @KafkaListener(
        topics = ["\${app.archive.stream.topic:archive-meta.changed}"],
        groupId = ArchiveMetaProjectionService.CONSUMER,
        properties = [KafkaOffsets.FROM_EARLIEST],
        containerFactory = ArchiveStreamTopicConfig.LISTENER_FACTORY,
    )
    fun onProjection(payload: String) {
        val message = objectMapper.readValue(payload, ArchiveChangeMessage::class.java)
        val result = archiveMetaProjectionService.handle(message)
        log.debug("아카이브 조회용 메타 반영. eventId={} result={}", message.eventId, result)
    }

    @KafkaListener(
        topics = ["\${app.archive.stream.dead-letter-topic:archive-meta.changed-dlt}"],
        groupId = ArchiveDeadLetterService.CONSUMER,
        properties = [KafkaOffsets.FROM_EARLIEST],
        containerFactory = ArchiveStreamTopicConfig.DEAD_LETTER_LISTENER_FACTORY,
    )
    fun onDeadLetter(record: ConsumerRecord<String, String>) {
        archiveDeadLetterService.record(
            FailedArchiveChange(
                consumerName = header(record, KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP) ?: UNKNOWN_CONSUMER,
                payload = record.value(),
                errorType =
                    header(record, KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN)
                        ?: header(record, KafkaHeaders.DLT_EXCEPTION_FQCN),
                fallbackEventId = "unreadable-${record.partition()}-${record.offset()}",
            ),
        )
    }

    private fun header(
        record: ConsumerRecord<String, String>,
        name: String,
    ): String? =
        record
            .headers()
            .lastHeader(name)
            ?.value()
            ?.toString(Charsets.UTF_8)

    companion object {
        private const val UNKNOWN_CONSUMER: String = "unknown"
    }
}
