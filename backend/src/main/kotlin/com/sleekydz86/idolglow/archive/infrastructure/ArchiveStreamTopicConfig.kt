package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveStreamProperties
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
import org.springframework.util.backoff.FixedBackOff

@Configuration
@ConditionalOnProperty(prefix = "app.archive.stream", name = ["enabled"], havingValue = "true")
class ArchiveStreamTopicConfig {
    @Bean
    fun archiveChangedTopic(properties: ArchiveStreamProperties): NewTopic =
        TopicBuilder
            .name(properties.topic)
            .partitions(PARTITIONS)
            .replicas(1)
            .build()

    @Bean
    fun archiveDeadLetterTopic(properties: ArchiveStreamProperties): NewTopic =
        TopicBuilder
            .name(properties.deadLetterTopic)
            .partitions(PARTITIONS)
            .replicas(1)
            .build()

    @Bean(LISTENER_FACTORY)
    fun archiveKafkaListenerContainerFactory(
        consumerFactory: ConsumerFactory<Any, Any>,
        kafkaTemplate: KafkaTemplate<String, String>,
        properties: ArchiveStreamProperties,
    ): ConcurrentKafkaListenerContainerFactory<String, String> {
        val factory = ConcurrentKafkaListenerContainerFactory<String, String>()
        factory.setConsumerFactory(consumerFactory)
        factory.setCommonErrorHandler(errorHandler(kafkaTemplate, properties))
        return factory
    }

    @Bean(DEAD_LETTER_LISTENER_FACTORY)
    fun archiveDeadLetterListenerContainerFactory(
        consumerFactory: ConsumerFactory<Any, Any>,
        properties: ArchiveStreamProperties,
    ): ConcurrentKafkaListenerContainerFactory<String, String> {
        val factory = ConcurrentKafkaListenerContainerFactory<String, String>()
        factory.setConsumerFactory(consumerFactory)
        factory.setCommonErrorHandler(
            DefaultErrorHandler(FixedBackOff(properties.retryIntervalMs, FixedBackOff.UNLIMITED_ATTEMPTS)),
        )
        return factory
    }

    private fun errorHandler(
        kafkaTemplate: KafkaTemplate<String, String>,
        properties: ArchiveStreamProperties,
    ): DefaultErrorHandler {
        val recoverer =
            DeadLetterPublishingRecoverer(kafkaTemplate) { record, _ ->
                TopicPartition(properties.deadLetterTopic, record.partition())
            }
        return DefaultErrorHandler(recoverer, FixedBackOff(properties.retryIntervalMs, properties.maxAttempts - 1))
    }

    companion object {
        const val LISTENER_FACTORY: String = "archiveKafkaListenerContainerFactory"
        const val DEAD_LETTER_LISTENER_FACTORY: String = "archiveDeadLetterListenerContainerFactory"
        private const val PARTITIONS: Int = 3
    }
}
