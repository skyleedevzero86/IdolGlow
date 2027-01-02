package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.EventMetaStreamProperties
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.common.TopicPartition
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory
import org.springframework.kafka.config.TopicBuilder
import org.springframework.kafka.core.ConsumerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.util.backoff.ExponentialBackOff
import org.springframework.util.backoff.FixedBackOff

@Configuration
@ConditionalOnProperty(prefix = "app.event-meta.stream", name = ["enabled"], havingValue = "true")
class EventMetaStreamTopicConfig {
    @Bean
    fun eventMetaChangedTopic(properties: EventMetaStreamProperties): NewTopic =
        TopicBuilder
            .name(properties.topic)
            .partitions(PARTITIONS)
            .replicas(1)
            .build()

    @Bean
    fun eventMetaDeadLetterTopic(properties: EventMetaStreamProperties): NewTopic =
        TopicBuilder
            .name(properties.deadLetterTopic)
            .partitions(PARTITIONS)
            .replicas(1)
            .build()

    @Bean
    fun eventMetaListenerErrorHandler(
        kafkaTemplate: KafkaTemplate<String, String>,
        properties: EventMetaStreamProperties,
    ): DefaultErrorHandler {
        val recoverer =
            DeadLetterPublishingRecoverer(kafkaTemplate) { record, _ ->
                TopicPartition(properties.deadLetterTopic, record.partition())
            }
        return DefaultErrorHandler(recoverer, FixedBackOff(properties.retryIntervalMs, properties.maxAttempts - 1))
    }

    @Bean(DEAD_LETTER_LISTENER_FACTORY)
    fun eventMetaDeadLetterListenerContainerFactory(
        consumerFactory: ConsumerFactory<Any, Any>,
        properties: EventMetaStreamProperties,
    ): ConcurrentKafkaListenerContainerFactory<String, String> {
        val untilRecorded = ExponentialBackOff(properties.retryIntervalMs, BACK_OFF_MULTIPLIER)
        untilRecorded.maxInterval = MAX_RETRY_INTERVAL_MS
        val factory = ConcurrentKafkaListenerContainerFactory<String, String>()
        factory.setConsumerFactory(consumerFactory)
        factory.setCommonErrorHandler(DefaultErrorHandler(untilRecorded))
        return factory
    }

    companion object {
        const val DEAD_LETTER_LISTENER_FACTORY: String = "eventMetaDeadLetterListenerContainerFactory"
        private const val BACK_OFF_MULTIPLIER: Double = 2.0
        private const val MAX_RETRY_INTERVAL_MS: Long = 30_000
        private const val PARTITIONS: Int = 3
    }
}
