package com.sleekydz86.idolglow.archive.domain

import java.time.LocalDateTime

data class ArchiveDeadLetterChange(
    val id: Long,
    val consumerName: String,
    val eventId: String,
    val payload: String,
    val reprocessedAt: LocalDateTime?,
)
