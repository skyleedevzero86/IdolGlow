package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsIncidentStatus
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobItem
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.time.LocalDateTime

interface OpsIncidentJpaRepository : JpaRepository<OpsIncident, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select incident from OpsIncident incident where incident.id = :id")
    fun findByIdForUpdate(id: Long): OpsIncident?

    @Query(
        "select incident.id from OpsIncident incident " +
            "where incident.ruleUid = :ruleUid and incident.fingerprint = :fingerprint " +
                "and incident.startsAt = :startsAt",
    )
    fun findIdByAlert(
        ruleUid: String,
        fingerprint: String,
        startsAt: LocalDateTime,
    ): Long?

    fun findTop50ByOrderByIdDesc(): List<OpsIncident>

    @Query(
        "select incident.id from OpsIncident incident where incident.status = :status " +
            "and (incident.analyzedAt is null or incident.analyzedAt < incident.evidenceCollectedAt)",
    )
    fun findUnanalyzedIds(status: OpsIncidentStatus): List<Long>

    fun findByStatusIn(statuses: Collection<OpsIncidentStatus>): List<OpsIncident>
}

interface OpsIncidentEventJpaRepository : JpaRepository<OpsIncidentEvent, Long> {
    fun findByIncidentIdOrderByIdAsc(incidentId: Long): List<OpsIncidentEvent>
}

interface OpsRecoveryJobJpaRepository : JpaRepository<OpsRecoveryJob, Long>

interface OpsRecoveryJobItemJpaRepository : JpaRepository<OpsRecoveryJobItem, Long> {
    fun findByJobIdOrderByIdAsc(jobId: Long): List<OpsRecoveryJobItem>

    @Query(
        "select item.deadLetterId from OpsRecoveryJobItem item, OpsRecoveryJob job " +
            "where item.jobId = job.id and job.status <> :finished",
    )
    fun findDeadLetterIdsOfUnfinishedJobs(finished: OpsRecoveryJobStatus): List<Long>
}
