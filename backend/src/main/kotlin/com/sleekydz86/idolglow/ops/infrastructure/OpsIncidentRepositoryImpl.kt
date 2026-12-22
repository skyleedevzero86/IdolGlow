package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsIncidentStatus
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Suppress("TooManyFunctions")
@Repository
class OpsIncidentRepositoryImpl(
    private val incidents: OpsIncidentJpaRepository,
    private val events: OpsIncidentEventJpaRepository,
    private val jdbc: NamedParameterJdbcTemplate,
) : OpsIncidentPort {
    override fun save(incident: OpsIncident): OpsIncident = incidents.saveAndFlush(incident)

    override fun findById(id: Long): OpsIncident? = incidents.findById(id).orElse(null)

    override fun findByIdForUpdate(id: Long): OpsIncident? = incidents.findByIdForUpdate(id)

    override fun findIdByAlert(
        ruleUid: String,
        fingerprint: String,
        startsAt: LocalDateTime,
    ): Long? = incidents.findIdByAlert(ruleUid, fingerprint, startsAt)

    override fun findRecent(): List<OpsIncident> = incidents.findTop50ByOrderByIdDesc()

    override fun findUnanalyzedOpenIds(): List<Long> = incidents.findUnanalyzedIds(OpsIncidentStatus.OPEN)

    override fun findActive(): List<OpsIncident> =
        incidents.findByStatusIn(listOf(OpsIncidentStatus.PROPOSED, OpsIncidentStatus.EXECUTING))

    override fun findProposedWithRejectedRequestIds(): List<Long> =
        jdbc.queryForList(
            "select i.id from ops_incident i join ops_change_request r on r.id = i.change_request_id " +
                "where i.status = 'PROPOSED' and r.status = 'REJECTED'",
            emptyMap<String, Any>(),
            Long::class.java,
        )

    override fun findRequestIdWithoutJob(
        type: String,
        target: String,
    ): List<Long> =
        jdbc.queryForList(
            "select r.id from ops_change_request r where r.type = :type and r.target = :target " +
                "and r.status in ('APPROVED', 'APPLIED') " +
                "and not exists (select 1 from ops_recovery_job j where j.change_request_id = r.id)",
            mapOf("type" to type, "target" to target),
            Long::class.java,
        )

    override fun requestStatuses(requestIds: Collection<Long>): Map<Long, String> {
        if (requestIds.isEmpty()) return emptyMap()
        return jdbc
            .query(
                "select id, status from ops_change_request where id in (:ids)",
                mapOf("ids" to requestIds),
            ) { rs, _ -> rs.getLong("id") to rs.getString("status") }
            .toMap()
    }

    override fun saveEvent(event: OpsIncidentEvent): OpsIncidentEvent = events.save(event)

    override fun findEvents(incidentId: Long): List<OpsIncidentEvent> = events.findByIncidentIdOrderByIdAsc(incidentId)
}
