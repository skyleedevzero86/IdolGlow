package com.sleekydz86.idolglow.ops.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(
    name = "ops_incident_event",
    indexes = [Index(name = "idx_ops_incident_event_incident", columnList = "incident_id, id")],
)
class OpsIncidentEvent(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "incident_id", nullable = false)
    val incidentId: Long,
    @Column(name = "event_type", nullable = false, length = 40)
    val eventType: String,
    @Column(nullable = false, length = 40)
    val actor: String,
    @Column(length = DETAIL_MAX)
    val detail: String?,
    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime,
) {
    companion object {
        const val SYSTEM_ACTOR: String = "system:ops-ai"
        private const val DETAIL_MAX: Int = 1000

        fun system(
            incidentId: Long,
            eventType: String,
            detail: String?,
            at: LocalDateTime,
        ): OpsIncidentEvent = OpsIncidentEvent(0L, incidentId, eventType, SYSTEM_ACTOR, detail?.take(DETAIL_MAX), at)

        fun user(
            incidentId: Long,
            userId: Long,
            eventType: String,
            detail: String?,
            at: LocalDateTime,
        ): OpsIncidentEvent = OpsIncidentEvent(0L, incidentId, eventType, "user:$userId", detail?.take(DETAIL_MAX), at)
    }
}
