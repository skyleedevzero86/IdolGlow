package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaChangeType
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMetaDeadLetterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMetaProjectionJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventOutboxJpaRepository
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.notification.infrastructure.NotificationJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.apache.kafka.clients.admin.Admin
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.admin.OffsetSpec
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.consumer.OffsetAndMetadata
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.serialization.StringDeserializer
import org.apache.kafka.common.serialization.StringSerializer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.config.KafkaListenerEndpointRegistry
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.DockerClientFactory
import org.testcontainers.kafka.KafkaContainer
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@DisplayName("공연 메타 이벤트 Kafka 공급 (Postgres + Kafka)")
class EventMetaKafkaPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var eventOutboxRelay: EventOutboxRelay

    @Autowired private lateinit var eventMetaOutboxRecorder: EventMetaOutboxRecorder

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var eventOutboxJpaRepository: EventOutboxJpaRepository

    @Autowired private lateinit var eventMetaProjectionJpaRepository: EventMetaProjectionJpaRepository

    @Autowired private lateinit var eventInterestService: EventInterestService

    @Autowired private lateinit var notificationJpaRepository: NotificationJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var eventMetaDeadLetterService: EventMetaDeadLetterService

    @Autowired private lateinit var eventMetaDeadLetterJpaRepository: EventMetaDeadLetterJpaRepository

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var kafkaListenerEndpointRegistry: KafkaListenerEndpointRegistry

    @AfterEach
    fun clean() {
        resumeKafka()
        jdbcTemplate.update("delete from consumed_event")
        jdbcTemplate.update("delete from event_meta_projection")
        jdbcTemplate.update("delete from event_outbox")
        jdbcTemplate.update("delete from event_interest")
        jdbcTemplate.update("delete from event_meta_dead_letter")
        jdbcTemplate.execute("drop table if exists shedlock")
        jdbcTemplate.update("delete from notifications where type = 'EVENT_INTEREST_CHANGED'")
    }

    @DisplayName("Kafka가 내려간 동안 바뀐 공연 N건은 outbox에 남았다가, 다시 올라오면 모두 반영되고 유실이 없다")
    @Test
    fun deliversEverythingAfterKafkaComesBack() {
        // given
        val globalIds = (1..EVENT_COUNT).map { savePerformanceChange() }
        pauseKafka()

        // when
        val sentWhileDown = eventOutboxRelay.relayOnce()
        val unsentWhileDown = unsentCount(globalIds)
        resumeKafka()
        val sentAfter = relayUntilAllSent()

        // then
        assertEquals(0, sentWhileDown)
        assertEquals(EVENT_COUNT, unsentWhileDown)
        assertEquals(EVENT_COUNT, sentAfter)
        val projected = awaitProjections(globalIds)
        assertEquals(globalIds.toSet(), projected.map { it.globalId }.toSet())
        assertTrue(projected.all { it.metaVersion == 1L })
    }

    @DisplayName("중계가 보낸 뒤 sent_at을 기록하기 전에 멈춰 같은 이벤트가 다시 보내져도, 소비자 결과는 한 번 처리한 것과 같다")
    @Test
    fun resendAfterCrashIsProcessedOnce() {
        // given
        val user = userJpaRepository.save(User.of(email = "t5${UUID.randomUUID().toString().take(8)}@idolglow.test"))
        val globalId = savePerformanceChange()
        eventInterestService.register(user.id, globalId)
        val scheduleEventId = recordChange(globalId, setOf("startDate"))
        eventOutboxRelay.relayOnce()
        awaitConsumed(scheduleEventId)
        jdbcTemplate.update("update event_outbox set sent_at = null where event_id = ?", scheduleEventId)

        // when
        val resent = eventOutboxRelay.relayOnce()
        val markerEventId = recordChange(globalId, setOf("translation"))
        eventOutboxRelay.relayOnce()
        awaitConsumed(markerEventId)

        // then
        assertEquals(1, resent)
        assertEquals(2, consumedCount(scheduleEventId))
        assertEquals(3L, eventMetaProjectionJpaRepository.findById(globalId).get().metaVersion)
        val alerts = notificationJpaRepository.findAllByUserIdOrderByCreatedAtDesc(user.id)
        assertEquals(listOf(NotificationType.EVENT_INTEREST_CHANGED), alerts.map { it.type })
    }

    @DisplayName("읽기 모델 소비자가 3번 연속 실패하면 실패 토픽을 거쳐 실패 목록에 남고, 원인을 없앤 뒤 관리 기능으로 다시 처리하면 반영된다")
    @Test
    fun deadLetterIsReprocessedByAdmin() {
        // given
        val globalId = savePerformanceChange()
        val createdEventId =
            jdbcTemplate.queryForObject(
                "select event_id from event_outbox where aggregate_id = ?",
                String::class.java,
                globalId,
            )!!
        eventOutboxRelay.relayOnce()
        awaitConsumed(createdEventId)

        // when
        val updatedEventId = recordChange(globalId, setOf("venue"))
        val deadLetter =
            withProjectionLocked(globalId) {
                eventOutboxRelay.relayOnce()
                awaitPendingDeadLetter(updatedEventId)
            }
        val reprocessed = eventMetaDeadLetterService.reprocess(deadLetter.id)
        val reprocessedAgain = runCatching { eventMetaDeadLetterService.reprocess(deadLetter.id) }

        // then
        assertEquals(EventMetaProjectionService.CONSUMER, deadLetter.consumerName)
        assertEquals("org.springframework.dao.CannotAcquireLockException", deadLetter.errorType)
        assertEquals(EventMetaApplyResult.APPLIED, reprocessed.result)
        assertEquals(2L, eventMetaProjectionJpaRepository.findById(globalId).get().metaVersion)
        assertTrue(eventMetaDeadLetterJpaRepository.findById(deadLetter.id).get().isReprocessed())
        assertTrue(reprocessedAgain.isFailure)
        assertEquals(emptyList<EventMetaDeadLetterView>(), eventMetaDeadLetterService.list(pendingOnly = true))
    }

    @DisplayName("읽을 수 없는 메시지가 오고 실패 목록 저장까지 막혀도 건너뛰지 않고, 저장이 되살아나면 소비자마다 한 건씩 남기고 다음 이벤트도 처리한다")
    @Test
    fun keepsUnreadableMessageWhileDeadLetterStoreIsDown() {
        // given
        jdbcTemplate.execute("alter table event_meta_dead_letter rename to $HIDDEN_TABLE")

        // when
        val reached =
            try {
                val before = endOffset(DLT)
                sendRaw("null")
                awaitUntil { endOffset(DLT) - before >= CONSUMER_COUNT }.also { Thread.sleep(STORE_DOWN_MILLIS) }
            } finally {
                jdbcTemplate.execute("alter table $HIDDEN_TABLE rename to event_meta_dead_letter")
            }
        val recorded = awaitUntil { unreadableConsumers().size >= CONSUMER_COUNT }
        val globalId = savePerformanceChange()
        eventOutboxRelay.relayOnce()
        awaitConsumed(createdEventId(globalId))

        // then
        assertEquals(true to true, reached to recorded)
        assertEquals(CONSUMER_GROUPS.sorted(), unreadableConsumers())
    }

    @DisplayName("소비자가 DB 에 반영한 뒤 offset 을 커밋하기 전에 죽어 Kafka 가 같은 이벤트를 다시 보내도, 읽기 모델과 알림은 한 번만 반영된다")
    @Test
    fun redeliveryAfterCrashBeforeOffsetCommitIsAppliedOnce() {
        // given
        val user = userJpaRepository.save(User.of(email = "t9${UUID.randomUUID().toString().take(8)}@idolglow.test"))
        val globalId = savePerformanceChange()
        eventInterestService.register(user.id, globalId)
        eventOutboxRelay.relayOnce()
        awaitConsumed(createdEventId(globalId))
        val offsetsBeforeChange = latestOffsets()
        val scheduleEventId = recordChange(globalId, setOf("startDate"))
        eventOutboxRelay.relayOnce()
        awaitConsumed(scheduleEventId)

        // when
        val rewound = rewindConsumerGroups(offsetsBeforeChange)
        val markerEventId = recordChange(globalId, setOf("translation"))
        eventOutboxRelay.relayOnce()
        awaitConsumed(markerEventId)
        val latest = latestOffsets()
        val committedAfter = CONSUMER_GROUPS.associateWith { committedOffsetsReaching(it, latest) }

        // then
        assertEquals(CONSUMER_GROUPS.associateWith { offsetsBeforeChange }, rewound)
        assertEquals(CONSUMER_GROUPS.associateWith { latest }, committedAfter)
        assertEquals(CONSUMER_COUNT, consumedCount(scheduleEventId))
        assertEquals(3L, eventMetaProjectionJpaRepository.findById(globalId).get().metaVersion)
        val alerts = notificationJpaRepository.findAllByUserIdOrderByCreatedAtDesc(user.id)
        assertEquals(listOf(NotificationType.EVENT_INTEREST_CHANGED), alerts.map { it.type })
        assertEquals(null, findPendingDeadLetter(scheduleEventId))
    }

    @DisplayName("다른 인스턴스가 중계 잠금을 잡고 있으면 이번 중계는 건너뛰고, 잠금이 풀리면 보낸다")
    @Test
    fun skipsWhileAnotherInstanceHoldsLock() {
        // given
        jdbcTemplate.execute(SHEDLOCK_DDL)
        val globalIds = (1..EVENT_COUNT).map { savePerformanceChange() }
        jdbcTemplate.update(
            "insert into shedlock (name, lock_until, locked_at, locked_by) " +
                "values (?, timezone('utc', current_timestamp) + interval '1 minute', " +
                "timezone('utc', current_timestamp), ?)",
            RELAY_LOCK,
            "other-instance",
        )

        // when
        eventOutboxRelay.relayScheduled()
        val unsentWhileLocked = unsentCount(globalIds)
        jdbcTemplate.update(
            "update shedlock set lock_until = timezone('utc', current_timestamp) where name = ?",
            RELAY_LOCK,
        )
        eventOutboxRelay.relayScheduled()

        // then
        assertEquals(EVENT_COUNT, unsentWhileLocked)
        assertEquals(0, unsentCount(globalIds))
        assertEquals(EVENT_COUNT, publishedEventIds(globalIds.toSet()).size)
    }

    @DisplayName("중계 두 개가 동시에 돌아도 하나만 실행돼 이벤트마다 Kafka에 한 번씩만 발행된다")
    @Test
    fun concurrentRelaysPublishEachEventOnce() {
        // given
        jdbcTemplate.execute(SHEDLOCK_DDL)
        val globalIds = (1..CONCURRENT_EVENT_COUNT).map { savePerformanceChange() }.toSet()
        val barrier = CyclicBarrier(2)

        // when
        val relays =
            (1..2).map {
                thread {
                    barrier.await()
                    eventOutboxRelay.relayScheduled()
                }
            }
        relays.forEach { it.join() }
        val published = publishedEventIds(globalIds)

        // then
        assertEquals(0, unsentCount(globalIds.toList()))
        assertEquals(CONCURRENT_EVENT_COUNT, published.size)
        assertEquals(published.size, published.toSet().size)
    }

    private fun unreadableConsumers(): List<String> =
        jdbcTemplate.queryForList(
            "select consumer_name from event_meta_dead_letter where payload = 'null' order by consumer_name",
            String::class.java,
        )

    private fun awaitUntil(reached: () -> Boolean): Boolean {
        val deadline = Instant.now().plus(WAIT)
        while (!reached() && Instant.now().isBefore(deadline)) Thread.sleep(POLL_MILLIS)
        return reached()
    }

    private fun endOffset(topic: String): Long =
        withAdmin { admin ->
            val partitions = topicPartitions(admin, topic).associateWith { OffsetSpec.latest() }
            admin.listOffsets(partitions).all().get().values.sumOf { it.offset() }
        }

    private fun sendRaw(payload: String) {
        KafkaProducer(
            mapOf<String, Any>(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers),
            StringSerializer(),
            StringSerializer(),
        ).use { it.send(ProducerRecord(TOPIC, "unreadable", payload)).get() }
    }

    private fun publishedEventIds(globalIds: Set<String>): List<String> =
        KafkaConsumer<String, String>(
            mapOf(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG to false,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG to StringDeserializer::class.java,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG to StringDeserializer::class.java,
            ),
        ).use { consumer ->
            val partitions = consumer.partitionsFor(TOPIC).map { TopicPartition(it.topic(), it.partition()) }
            consumer.assign(partitions)
            consumer.seekToBeginning(partitions)
            val end = consumer.endOffsets(partitions)
            val eventIds = mutableListOf<String>()
            while (partitions.any { consumer.position(it) < end.getValue(it) }) {
                consumer
                    .poll(Duration.ofMillis(POLL_MILLIS))
                    .filter { it.key() in globalIds }
                    .forEach { eventIds += objectMapper.readValue(it.value(), EventMetaMessage::class.java).eventId }
            }
            eventIds
        }

    private fun createdEventId(globalId: String): String =
        jdbcTemplate.queryForObject(
            "select event_id from event_outbox where aggregate_id = ? and event_type = 'CREATED'",
            String::class.java,
            globalId,
        )!!

    private fun <T> withAdmin(block: (Admin) -> T): T =
        Admin.create(mapOf(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers)).use(block)

    private fun topicPartitions(
        admin: Admin,
        topic: String = TOPIC,
    ): List<TopicPartition> =
        admin
            .describeTopics(listOf(topic))
            .allTopicNames()
            .get()
            .getValue(topic)
            .partitions()
            .map { TopicPartition(topic, it.partition()) }

    private fun latestOffsets(): Map<TopicPartition, Long> =
        withAdmin { admin ->
            val request = topicPartitions(admin).associateWith { OffsetSpec.latest() }
            admin
                .listOffsets(request)
                .all()
                .get()
                .mapValues { it.value.offset() }
        }

    private fun committedOffsets(group: String): Map<TopicPartition, Long> =
        withAdmin { admin ->
            admin
                .listConsumerGroupOffsets(group)
                .partitionsToOffsetAndMetadata()
                .get()
                .filterKeys { it.topic() == TOPIC }
                .mapValues { it.value.offset() }
        }

    private fun committedOffsetsReaching(
        group: String,
        target: Map<TopicPartition, Long>,
    ): Map<TopicPartition, Long> {
        val deadline = Instant.now().plus(WAIT)
        var committed = committedOffsets(group)
        while (committed != target && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            committed = committedOffsets(group)
        }
        return committed
    }

    private fun rewindConsumerGroups(offsets: Map<TopicPartition, Long>): Map<String, Map<TopicPartition, Long>> {
        val containers = kafkaListenerEndpointRegistry.allListenerContainers.filter { it.groupId in CONSUMER_GROUPS }
        containers.forEach { it.stop() }
        withAdmin { admin ->
            CONSUMER_GROUPS.forEach { group ->
                admin.alterConsumerGroupOffsets(group, offsets.mapValues { OffsetAndMetadata(it.value) }).all().get()
            }
        }
        val rewound = CONSUMER_GROUPS.associateWith { committedOffsets(it) }
        containers.forEach { it.start() }
        return rewound
    }

    private fun withProjectionLocked(
        globalId: String,
        block: () -> EventMetaDeadLetterView,
    ): EventMetaDeadLetterView {
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            thread {
                transactionTemplate.executeWithoutResult {
                    jdbcTemplate.queryForList(
                        "select global_id from event_meta_projection where global_id = ? for update",
                        globalId,
                    )
                    locked.countDown()
                    release.await(WAIT.seconds, TimeUnit.SECONDS)
                }
            }
        locked.await(WAIT.seconds, TimeUnit.SECONDS)
        try {
            return block()
        } finally {
            release.countDown()
            holder.join()
        }
    }

    private fun awaitPendingDeadLetter(eventId: String): EventMetaDeadLetterView {
        val deadline = Instant.now().plus(WAIT)
        var found = findPendingDeadLetter(eventId)
        while (found == null && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
            found = findPendingDeadLetter(eventId)
        }
        return requireNotNull(found) { "실패 목록에 남지 않았습니다. eventId=$eventId" }
    }

    private fun findPendingDeadLetter(eventId: String): EventMetaDeadLetterView? =
        eventMetaDeadLetterService.list(pendingOnly = true).firstOrNull { it.eventId == eventId }

    private fun recordChange(
        globalId: String,
        changedFields: Set<String>,
    ): String =
        transactionTemplate.execute {
            val master = requireNotNull(eventMasterJpaRepository.findByGlobalId(globalId))
            eventMetaOutboxRecorder.record(master, EventMetaChangeType.UPDATED, changedFields).eventId
        }!!

    private fun consumedCount(eventId: String): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from consumed_event where event_id = ?",
            Int::class.java,
            eventId,
        )!!

    private fun awaitConsumed(eventId: String) {
        val deadline = Instant.now().plus(WAIT)
        while (consumedCount(eventId) < CONSUMER_COUNT && Instant.now().isBefore(deadline)) {
            Thread.sleep(POLL_MILLIS)
        }
        assertEquals(CONSUMER_COUNT, consumedCount(eventId))
    }

    private fun savePerformanceChange(): String {
        val globalId = UUID.randomUUID().toString()
        transactionTemplate.executeWithoutResult {
            val master =
                eventMasterJpaRepository.save(
                    EventMaster(
                        globalId = globalId,
                        title = "공연 ${globalId.take(8)}",
                        normalizedTitle = "공연${globalId.take(8)}",
                        startDate = LocalDate.of(2026, 12, 1),
                        endDate = LocalDate.of(2026, 12, 3),
                        venue = "세종문화회관",
                        normalizedVenue = "세종문화회관",
                        status = EventMasterStatus.ACTIVE,
                    ),
                )
            eventMetaOutboxRecorder.record(master, EventMetaChangeType.CREATED, emptySet())
        }
        return globalId
    }

    private fun unsentCount(globalIds: List<String>): Int =
        eventOutboxJpaRepository.findAll().count { it.aggregateId in globalIds && it.sentAt == null }

    private fun relayUntilAllSent(): Int {
        val deadline = Instant.now().plus(WAIT)
        var sent = 0
        while (sent < EVENT_COUNT && Instant.now().isBefore(deadline)) {
            sent += eventOutboxRelay.relayOnce()
            if (sent < EVENT_COUNT) Thread.sleep(POLL_MILLIS)
        }
        return sent
    }

    private fun awaitProjections(globalIds: List<String>) =
        run {
            val deadline = Instant.now().plus(WAIT)
            var rows = eventMetaProjectionJpaRepository.findAllById(globalIds)
            while (rows.size < globalIds.size && Instant.now().isBefore(deadline)) {
                Thread.sleep(POLL_MILLIS)
                rows = eventMetaProjectionJpaRepository.findAllById(globalIds)
            }
            rows
        }

    private fun pauseKafka() {
        DockerClientFactory
            .instance()
            .client()
            .pauseContainerCmd(kafka.containerId)
            .exec()
        paused = true
    }

    private fun resumeKafka() {
        if (!paused) return
        DockerClientFactory
            .instance()
            .client()
            .unpauseContainerCmd(kafka.containerId)
            .exec()
        paused = false
    }

    companion object {
        private const val EVENT_COUNT: Int = 5
        private const val CONSUMER_COUNT: Int = 2
        private val CONSUMER_GROUPS: List<String> =
            listOf(EventMetaProjectionService.CONSUMER, EventInterestAlertService.CONSUMER)
        private const val CONCURRENT_EVENT_COUNT: Int = 30
        private const val TOPIC: String = "event-meta.changed.test"
        private const val DLT: String = "event-meta.changed.test-dlt"
        private const val HIDDEN_TABLE: String = "event_meta_dead_letter_hidden"
        private const val STORE_DOWN_MILLIS: Long = 5_000
        private const val RELAY_LOCK: String = "eventOutboxRelay"
        private const val SHEDLOCK_DDL: String =
            "create table if not exists shedlock (name varchar(64) not null primary key, " +
                "lock_until timestamp(6) not null, locked_at timestamp(6) not null, locked_by varchar(255) not null)"
        private const val POLL_MILLIS: Long = 500
        private val WAIT: Duration = Duration.ofSeconds(60)
        private var paused: Boolean = false

        @JvmStatic
        val kafka: KafkaContainer = KafkaContainer("apache/kafka:3.9.1").apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun kafkaProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers)
            registry.add("spring.kafka.consumer.auto-offset-reset") { "earliest" }
            registry.add("spring.kafka.producer.properties.max.block.ms") { "3000" }
            registry.add("spring.kafka.producer.properties.request.timeout.ms") { "2000" }
            registry.add("spring.kafka.producer.properties.delivery.timeout.ms") { "3000" }
            registry.add("app.event-meta.stream.enabled") { "true" }
            registry.add("app.event-meta.stream.topic") { TOPIC }
            registry.add("app.event-meta.stream.send-timeout-seconds") { "4" }
            registry.add("app.event-meta.stream.dead-letter-topic") { DLT }
            registry.add("app.event-meta.stream.retry-interval-ms") { "500" }
            registry.add("app.event-meta.stream.relay-interval-ms") { "3600000" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "create" }
        }
    }
}
