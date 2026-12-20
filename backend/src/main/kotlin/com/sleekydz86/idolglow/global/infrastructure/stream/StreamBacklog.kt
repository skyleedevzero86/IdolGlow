package com.sleekydz86.idolglow.global.infrastructure.stream

import java.time.LocalDateTime

data class StreamBacklogCounts(
    val unsent: Long,
    val oldestUnsentAt: LocalDateTime?,
    val pendingDeadLetters: Long,
)

data class StreamUnsentEvent(
    val id: Long,
    val eventId: String,
    val type: String,
    val target: String,
    val createdAt: LocalDateTime,
)

data class StreamBacklog(
    val stream: String,
    val enabled: Boolean,
    val unsent: Long,
    val oldestUnsentAt: LocalDateTime?,
    val pendingDeadLetters: Long,
    val oldestUnsent: List<StreamUnsentEvent>,
)
