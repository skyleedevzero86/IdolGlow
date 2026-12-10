package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDateTime

@Entity
@Table(
    name = "archive_outbox",
    uniqueConstraints = [UniqueConstraint(name = "uk_archive_outbox_event_id", columnNames = ["event_id"])],
)
class ArchiveOutbox(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "event_id", nullable = false, length = 36)
    val eventId: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: ArchiveTargetType,
    @Column(name = "target_id", nullable = false)
    val targetId: Long,
    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false, length = 20)
    val changeType: ArchiveChangeType,
    @Column(nullable = false)
    val version: Long,
    @Column(nullable = false, columnDefinition = "TEXT")
    val payload: String,
    @Column(name = "schema_version", nullable = false)
    val schemaVersion: Int,
    @Column(name = "sent_at")
    var sentAt: LocalDateTime? = null,
) : BaseEntity() {
    fun messageKey(): String = "$targetType:$targetId"

    fun markSent(at: LocalDateTime) {
        sentAt = at
    }
}
