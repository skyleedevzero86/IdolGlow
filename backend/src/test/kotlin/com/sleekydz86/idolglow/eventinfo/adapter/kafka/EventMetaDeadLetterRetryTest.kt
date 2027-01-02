package com.sleekydz86.idolglow.eventinfo.adapter.kafka

import com.sleekydz86.idolglow.eventinfo.application.EventInterestAlertService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaDeadLetterService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaStreamProperties
import com.sleekydz86.idolglow.eventinfo.application.FailedEventMetaRecord
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMetaStreamTopicConfig
import io.mockk.every
import io.mockk.mockk
import org.apache.kafka.clients.consumer.Consumer
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.MockConsumer
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.serialization.StringDeserializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.kafka.annotation.EnableKafka
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory
import org.springframework.kafka.core.ConsumerFactory
import org.springframework.kafka.core.DefaultKafkaConsumerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.CommonErrorHandler
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@DisplayName("공연 실패 메시지를 실패 목록에 남기지 못했을 때")
class EventMetaDeadLetterRetryTest {
    private val topic = TopicPartition(TOPIC, 0)
    private val consumer = AtomicReference<MockConsumer<Any, Any>>()
    private val recorded = CopyOnWriteArrayList<FailedEventMetaRecord>()
    private val deadLetterService = mockk<EventMetaDeadLetterService>()

    @DisplayName("저장이 세 번 넘게 실패해도 건너뛰지 않고, DB 가 돌아오면 실패 목록에 남긴 뒤에만 넘어간다")
    @Test
    fun retriesUntilRecorded() {
        // given
        every { deadLetterService.record(any()) } answers {
            recorded += firstArg<FailedEventMetaRecord>()
            if (recorded.size <= FAILURES) {
                deliver(PAYLOAD)
                throw DataAccessResourceFailureException("DB 연결 끊김")
            }
            true
        }

        // when
        val committedOffsets = runUntilCommitted(PAYLOAD)

        // then
        assertEquals(1L, committedOffsets)
        assertEquals(FAILURES + 1, recorded.size)
        assertEquals(setOf(PAYLOAD), recorded.map { it.payload }.toSet())
    }

    @DisplayName("내용이 빈 실패 메시지도 빈 글로 남기고 넘어가 뒤 메시지를 막지 않는다")
    @Test
    fun recordsEmptyPayload() {
        // given
        every { deadLetterService.record(any()) } answers { recorded.add(firstArg()) }

        // when
        val committedOffsets = runUntilCommitted(null)

        // then
        assertEquals(1L, committedOffsets)
        assertEquals(listOf("" to "unreadable-0-0"), recorded.map { it.payload to it.fallbackEventId })
    }

    private fun runUntilCommitted(payload: String?): Long? {
        var committed: Long? = null
        ApplicationContextRunner()
            .withPropertyValues("app.event-meta.stream.enabled=true")
            .withBean(EventMetaStreamProperties::class.java, { EventMetaStreamProperties(true, retryIntervalMs = 5) })
            .withBean(ObjectMapper::class.java, { ObjectMapper() })
            .withBean(EventMetaProjectionService::class.java, { mockk() })
            .withBean(EventInterestAlertService::class.java, { mockk() })
            .withBean(EventMetaDeadLetterService::class.java, { deadLetterService })
            .withBean(ConsumerFactory::class.java, { consumerFactory(payload) })
            .withUserConfiguration(
                KafkaTestConfig::class.java,
                EventMetaStreamTopicConfig::class.java,
                EventMetaKafkaListener::class.java,
            ).run { committed = awaitCommitted() }
        return committed
    }

    private fun awaitCommitted(): Long? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (System.nanoTime() < deadline) {
            val offset = consumer.get()?.committed(setOf(topic))?.get(topic)?.offset()
            if (offset != null && offset > 0) return offset
            Thread.sleep(POLL_MILLIS)
        }
        return null
    }

    private fun deliver(payload: String?) {
        val record = ConsumerRecord<Any, Any>(TOPIC, 0, 0L, "gid", payload)
        consumer.get().schedulePollTask { consumer.get().addRecord(record) }
    }

    private fun consumerFactory(payload: String?): ConsumerFactory<Any, Any> =
        object : DefaultKafkaConsumerFactory<Any, Any>(CONFIG) {
            override fun createRawConsumer(configProps: Map<String, Any>): Consumer<Any, Any> {
                val created = MockConsumer<Any, Any>("earliest")
                if (configProps[ConsumerConfig.GROUP_ID_CONFIG] == EventMetaDeadLetterService.CONSUMER) {
                    consumer.set(created)
                    created.updateBeginningOffsets(mapOf(topic to 0L))
                    created.schedulePollTask { created.rebalance(listOf(topic)) }
                    deliver(payload)
                }
                return created
            }
        }

    @Configuration
    @EnableKafka
    class KafkaTestConfig {
        @Bean
        fun kafkaTemplate(): KafkaTemplate<String, String> = mockk(relaxed = true)

        @Bean
        fun kafkaListenerContainerFactory(
            consumerFactory: ConsumerFactory<Any, Any>,
            errorHandler: CommonErrorHandler,
        ): ConcurrentKafkaListenerContainerFactory<Any, Any> {
            val factory = ConcurrentKafkaListenerContainerFactory<Any, Any>()
            factory.setConsumerFactory(consumerFactory)
            factory.setCommonErrorHandler(errorHandler)
            return factory
        }
    }

    companion object {
        private const val TOPIC = "event-meta.changed-dlt"
        private const val PAYLOAD = "{\"eventId\":\"evt-1\"}"
        private const val FAILURES = 6
        private const val WAIT_SECONDS = 10L
        private const val POLL_MILLIS = 20L
        private val CONFIG: Map<String, Any> =
            mapOf(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG to "127.0.0.1:9",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG to StringDeserializer::class.java,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG to StringDeserializer::class.java,
            )
    }
}
