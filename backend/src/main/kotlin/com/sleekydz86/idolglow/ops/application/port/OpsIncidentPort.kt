package com.sleekydz86.idolglow.ops.application.port

import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import java.time.LocalDateTime

@Suppress("TooManyFunctions")
interface OpsIncidentPort {
    fun save(incident: OpsIncident): OpsIncident

    fun findById(id: Long): OpsIncident?

    fun findByIdForUpdate(id: Long): OpsIncident?

    fun findIdByAlert(
        ruleUid: String,
        fingerprint: String,
        startsAt: LocalDateTime,
    ): Long?

    fun findRecent(): List<OpsIncident>

    fun findUnanalyzedOpenIds(): List<Long>

    fun findActive(): List<OpsIncident>

    fun findProposedWithRejectedRequestIds(): List<Long>

    fun findRequestIdWithoutJob(
        type: String,
        target: String,
    ): List<Long>

    fun requestStatuses(requestIds: Collection<Long>): Map<Long, String>

    fun saveEvent(event: OpsIncidentEvent): OpsIncidentEvent

    fun findEvents(incidentId: Long): List<OpsIncidentEvent>
}
