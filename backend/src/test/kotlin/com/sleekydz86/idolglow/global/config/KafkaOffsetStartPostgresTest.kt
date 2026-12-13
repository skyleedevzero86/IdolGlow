package com.sleekydz86.idolglow.global.config

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.eventinfo.application.EventInterestAlertService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaDeadLetterService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaOutboxRecorder
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionService
import com.sleekydz86.idolglow.eventinfo.application.EventOutboxRelay
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaChangeType
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.apache.kafka.clients.admin.Admin
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.errors.GroupIdNotFoundException
import org.apache.kafka.common.errors.GroupNotEmptyException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.config.KafkaListenerEndpointRegistry
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.support.KafkaHeaders
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.kafka.KafkaContainer
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

@DisplayName("Kafka 리스너 시작 위치 (Postgres + Kafka, 운영과 같은 latest 기본값)")
class KafkaOffsetStartPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var kafkaListenerEndpointRegistry: KafkaListenerEndpointRegistry

    @Autowired private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired private lateinit var eventOutboxRelay: EventOutboxRelay

    @Autowired private lateinit var eventMetaOutboxRecorder: EventMetaOutboxRecorder

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private val token = UUID.randomUUID().toString()

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from consumed_event")
        jdbcTemplate.update("delete from event_meta_projection")
        jdbcTemplate.update("delete from event_outbox")
        jdbcTemplate.update("delete from event_meta_dead_letter")
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from event_master where global_id = ?", token)
    }

    @DisplayName("저장된 위치가 없는 소비 묶음은 리스너가 붙기 전에 쌓인 메시지도 토픽 처음부터 읽어 처리한다")
    @Test
    fun listenersReadMessagesSentBeforeTheyJoined() {
        // given
        val containers = kafkaListenerEndpointRegistry.allListenerContainers
        containers.forEach { it.stop() }
        deleteConsumerGroups(containers.mapNotNull { it.groupId })
        val eventId = relayPerformanceChange()
        val archiveEventId = sendArchiveChange()
        sendDeadLetter(EVENT_DLT, EventMetaProjectionService.CONSUMER)
        sendDeadLetter(ARCHIVE_DLT, ArchiveMetaProjectionService.CONSUMER)

        // when
        containers.forEach { it.start() }
        val processed = awaitProcessed(eventId, archiveEventId)

        // then
        assertEquals(EXPECTED_GROUPS, containers.mapNotNull { it.groupId }.toSet())
        assertEquals(EXPECTED_GROUPS.associateWith { true }, processed)
    }

    private fun relayPerformanceChange(): String {
        val eventId =
            transactionTemplate.execute {
                val master =
                    eventMasterJpaRepository.save(
                        EventMaster(
                            globalId = token,
                            title = "시작 위치 공연",
                            normalizedTitle = "시작위치공연",
                            startDate = LocalDate.of(2026, 12, 1),
                            endDate = LocalDate.of(2026, 12, 3),
                            venue = "세종문화회관",
                            normalizedVenue = "세종문화회관",
                            status = EventMasterStatus.ACTIVE,
                        ),
                    )
                eventMetaOutboxRecorder.record(master, EventMetaChangeType.CREATED, emptySet()).eventId
            }!!
        assertEquals(1, eventOutboxRelay.relayOnce())
        return eventId
    }

    private fun sendArchiveChange(): String {
        val message =
            ArchiveChangeMessage(
                eventId = UUID.randomUUID().toString(),
                changeType = "CREATED",
                targetType = "SCHOOL",
                targetId = ARCHIVE_TARGET,
                version = 1,
                occurredAt = "2026-12-11T10:00:00+09:00",
                snapshot = ArchiveChangeSnapshot("시작 위치 변경", "요약", listOf("여행"), "news", null, false),
            )
        kafkaTemplate
            .send(ARCHIVE_TOPIC, message.messageKey(), objectMapper.writeValueAsString(message))
            .get(SEND_SECONDS, TimeUnit.SECONDS)
        return message.eventId
    }

    private fun sendDeadLetter(
        topic: String,
        originalGroup: String,
    ) {
        val record = ProducerRecord<String, String>(topic, token, deadLetterPayload(topic))
        record.headers().add(KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP, originalGroup.toByteArray())
        kafkaTemplate.send(record).get(SEND_SECONDS, TimeUnit.SECONDS)
    }

    private fun deadLetterPayload(topic: String): String = "$topic:$token"

    private fun deleteConsumerGroups(groups: List<String>) {
        Admin.create(mapOf(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers)).use { admin ->
            groups.forEach { group -> deleteWhenEmpty(admin, group) }
        }
    }

    private fun deleteWhenEmpty(
        admin: Admin,
        group: String,
    ) {
        val deadline = Instant.now().plus(WAIT)
        while (true) {
            try {
                admin.deleteConsumerGroups(listOf(group)).all().get()
                return
            } catch (e: ExecutionException) {
                if (e.cause is GroupIdNotFoundException) return
                if (e.cause !is GroupNotEmptyException || Instant.now().isAfter(deadline)) throw e
                Thread.sleep(POLL_MILLIS)
            }
        }
    }

    private fun awaitProcessed(
        eventId: String,
        archiveEventId: String,
    ): Map<String, Boolean> {
        val deadline = Instant.now().plus(WAIT)
        var processed = processed(eventId, archiveEventId)
        while (processed.containsValue(false) && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            processed = processed(eventId, archiveEventId)
        }
        return processed
    }

    private fun processed(
        eventId: String,
        archiveEventId: String,
    ): Map<String, Boolean> =
        mapOf(
            EventMetaProjectionService.CONSUMER to consumed(EventMetaProjectionService.CONSUMER, eventId),
            EventInterestAlertService.CONSUMER to consumed(EventInterestAlertService.CONSUMER, eventId),
            ArchiveMetaProjectionService.CONSUMER to consumed(ArchiveMetaProjectionService.CONSUMER, archiveEventId),
            EventMetaDeadLetterService.CONSUMER to deadLetterSaved("event_meta_dead_letter", EVENT_DLT),
            ArchiveDeadLetterService.CONSUMER to deadLetterSaved("archive_dead_letter", ARCHIVE_DLT),
        )

    private fun consumed(
        consumer: String,
        eventId: String,
    ): Boolean =
        count("select count(*) from consumed_event where consumer_name = ? and event_id = ?", consumer, eventId) == 1

    private fun deadLetterSaved(
        table: String,
        topic: String,
    ): Boolean = count("select count(*) from $table where payload = ?", deadLetterPayload(topic)) == 1

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    companion object {
        private const val EVENT_TOPIC: String = "event-meta.changed.offset-test"
        private const val EVENT_DLT: String = "event-meta.changed.offset-test-dlt"
        private const val ARCHIVE_TOPIC: String = "archive-meta.changed.offset-test"
        private const val ARCHIVE_DLT: String = "archive-meta.changed.offset-test-dlt"
        private const val ARCHIVE_TARGET: Long = 7_100_001
        private const val SEND_SECONDS: Long = 10
        private const val POLL_MILLIS: Long = 500
        private val WAIT: Duration = Duration.ofSeconds(30)
        private val EXPECTED_GROUPS: Set<String> =
            setOf(
                EventMetaProjectionService.CONSUMER,
                EventInterestAlertService.CONSUMER,
                EventMetaDeadLetterService.CONSUMER,
                ArchiveMetaProjectionService.CONSUMER,
                ArchiveDeadLetterService.CONSUMER,
            )

        @JvmStatic
        val kafka: KafkaContainer = KafkaContainer("apache/kafka:3.9.1").apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun kafkaProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers)
            registry.add("spring.kafka.consumer.auto-offset-reset") { "latest" }
            registry.add("spring.kafka.producer.properties.max.block.ms") { "3000" }
            registry.add("spring.kafka.producer.properties.request.timeout.ms") { "2000" }
            registry.add("spring.kafka.producer.properties.delivery.timeout.ms") { "3000" }
            registry.add("app.event-meta.stream.enabled") { "true" }
            registry.add("app.event-meta.stream.topic") { EVENT_TOPIC }
            registry.add("app.event-meta.stream.dead-letter-topic") { EVENT_DLT }
            registry.add("app.event-meta.stream.send-timeout-seconds") { "4" }
            registry.add("app.event-meta.stream.relay-interval-ms") { "3600000" }
            registry.add("app.archive.stream.enabled") { "true" }
            registry.add("app.archive.stream.topic") { ARCHIVE_TOPIC }
            registry.add("app.archive.stream.dead-letter-topic") { ARCHIVE_DLT }
            registry.add("app.archive.stream.send-timeout-seconds") { "4" }
            registry.add("app.archive.stream.relay-interval-ms") { "3600000" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "create" }
        }
    }
}
