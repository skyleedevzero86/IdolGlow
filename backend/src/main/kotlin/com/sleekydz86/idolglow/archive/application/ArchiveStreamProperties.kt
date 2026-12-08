package com.sleekydz86.idolglow.archive.application

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.archive.stream")
data class ArchiveStreamProperties(
    val enabled: Boolean = false,
    val topic: String = "archive-meta.changed",
    val relayBatchSize: Int = 100,
    val sendTimeoutSeconds: Long = 5,
    val retentionDays: Long = 7,
    val deletedMarkRetentionDays: Long = 7,
    val deadLetterTopic: String = "archive-meta.changed-dlt",
    val maxAttempts: Long = 3,
    val retryIntervalMs: Long = 1000,
)
