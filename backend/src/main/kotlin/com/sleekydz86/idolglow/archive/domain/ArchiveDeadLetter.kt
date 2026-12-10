package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDateTime

@Entity
@Table(
    name = "archive_dead_letter",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_archive_dead_letter_consumer_event", columnNames = ["consumer_name", "event_id"]),
    ],
)
class ArchiveDeadLetter(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "consumer_name", nullable = false, length = 80)
    val consumerName: String,
    @Column(name = "event_id", nullable = false, length = 80)
    val eventId: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    val payload: String,
    @Column(name = "error_type", length = 255)
    val errorType: String?,
    @Column(name = "failed_at", nullable = false)
    val failedAt: LocalDateTime,
    @Column(name = "reprocessed_at")
    var reprocessedAt: LocalDateTime? = null,
) : BaseEntity() {
    fun isReprocessed(): Boolean = reprocessedAt != null

    fun markReprocessed(at: LocalDateTime) {
        check(reprocessedAt == null) { "이미 다시 처리한 실패 건입니다. id=$id" }
        reprocessedAt = at
    }
}
