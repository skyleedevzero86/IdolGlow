package com.sleekydz86.idolglow.archive.adapter.kafka

import com.sleekydz86.idolglow.archive.application.ArchiveSearchIndexService
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveStreamTopicConfig
import com.sleekydz86.idolglow.global.config.KafkaOffsets
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

@Component
@ConditionalOnExpression("\${app.archive.stream.enabled:false} and \${app.archive.search.enabled:false}")
class ArchiveSearchKafkaListener(
    private val objectMapper: ObjectMapper,
    private val archiveSearchIndexService: ArchiveSearchIndexService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @KafkaListener(
        topics = ["\${app.archive.stream.topic:archive-meta.changed}"],
        groupId = ArchiveSearchIndexService.CONSUMER,
        properties = [KafkaOffsets.FROM_EARLIEST],
        containerFactory = ArchiveStreamTopicConfig.LISTENER_FACTORY,
    )
    fun onSearchIndex(payload: String) {
        val message = objectMapper.readValue(payload, ArchiveChangeMessage::class.java)
        val result = archiveSearchIndexService.handle(message)
        log.debug("아카이브 검색 색인 반영. eventId={} result={}", message.eventId, result)
    }
}
