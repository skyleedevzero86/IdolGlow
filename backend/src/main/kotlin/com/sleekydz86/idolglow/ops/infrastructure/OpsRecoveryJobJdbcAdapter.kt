package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryItemResult
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLease
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLeasePort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryOwnershipLostException
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobItem
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobStatus
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryOutcome
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Suppress("TooManyFunctions")
@Repository
class OpsRecoveryJobJdbcAdapter(
    private val jobs: OpsRecoveryJobJpaRepository,
    private val items: OpsRecoveryJobItemJpaRepository,
    private val jdbc: JdbcTemplate,
) : OpsRecoveryJobPort,
    OpsRecoveryLeasePort {
    override fun create(
        job: OpsRecoveryJob,
        deadLetterIds: List<Long>,
    ): OpsRecoveryJob {
        val saved = jobs.saveAndFlush(job)
        items.saveAllAndFlush(deadLetterIds.map { OpsRecoveryJobItem(jobId = saved.id, deadLetterId = it) })
        return saved
    }

    override fun findById(id: Long): OpsRecoveryJob? = jobs.findById(id).orElse(null)

    override fun findItems(jobId: Long): List<OpsRecoveryJobItem> = items.findByJobIdOrderByIdAsc(jobId)

    override fun activeDeadLetterIds(): Set<Long> =
        items.findDeadLetterIdsOfUnfinishedJobs(OpsRecoveryJobStatus.FINISHED).toSet()

    override fun dbNow(): LocalDateTime = jdbc.queryForObject("select $DB_NOW", LocalDateTime::class.java)!!

    override fun claimNext(
        owner: String,
        leaseUntil: LocalDateTime,
    ): Long? =
        jdbc
            .queryForList("select id from ops_recovery_job where $CLAIMABLE order by id limit 5", Long::class.java)
            .firstOrNull { id -> tryClaim(id, owner, leaseUntil) }

    override fun tryClaim(
        jobId: Long,
        owner: String,
        leaseUntil: LocalDateTime,
    ): Boolean =
        jdbc.update(
            "update ops_recovery_job set status = 'RUNNING', owner = ?, lease_until = ?, " +
                "updated_at = $DB_NOW where id = ? and ($CLAIMABLE)",
            owner,
            leaseUntil,
            jobId,
        ) == 1

    override fun renew(
        lease: OpsRecoveryLease,
        leaseUntil: LocalDateTime,
    ) {
        owned(lease, jdbc.update("update ops_recovery_job set lease_until = ? where $OWNED", leaseUntil, *keys(lease)))
    }

    override fun recordItem(
        lease: OpsRecoveryLease,
        result: OpsRecoveryItemResult,
    ) {
        val updated =
            jdbc.update(
                "update ops_recovery_job_item set status = ?, error_type = ?, retryable = ?, updated_at = $DB_NOW " +
                    "where id = ? and job_id = ? and exists (select 1 from ops_recovery_job where $OWNED)",
                result.status.name,
                result.errorType?.take(ERROR_TYPE_MAX),
                result.retryable,
                result.itemId,
                lease.jobId,
                *keys(lease),
            )
        owned(lease, updated)
    }

    override fun waitDependency(
        lease: OpsRecoveryLease,
        nextAttemptAt: LocalDateTime,
    ) {
        val updated =
            jdbc.update(
                "update ops_recovery_job set status = 'WAITING_DEPENDENCY', owner = null, lease_until = null, " +
                    "next_attempt_at = ?, " +
                    "dependency_wait_started_at = coalesce(dependency_wait_started_at, $DB_NOW), " +
                    "updated_at = $DB_NOW where $OWNED",
                nextAttemptAt,
                *keys(lease),
            )
        owned(lease, updated)
    }

    override fun scheduleRetry(
        lease: OpsRecoveryLease,
        attempts: Int,
        nextAttemptAt: LocalDateTime,
    ) {
        val updated =
            jdbc.update(
                "update ops_recovery_job set status = 'PENDING', owner = null, lease_until = null, attempts = ?, " +
                    "next_attempt_at = ?, dependency_wait_started_at = null, updated_at = $DB_NOW where $OWNED",
                attempts,
                nextAttemptAt,
                *keys(lease),
            )
        owned(lease, updated)
    }

    override fun finish(
        lease: OpsRecoveryLease,
        attempts: Int,
        outcome: OpsRecoveryOutcome,
        failureReason: String?,
    ) {
        val updated =
            jdbc.update(
                "update ops_recovery_job set status = 'FINISHED', owner = null, lease_until = null, attempts = ?, " +
                    "outcome = ?, failure_reason = ?, finished_at = $DB_NOW, updated_at = $DB_NOW where $OWNED",
                attempts,
                outcome.name,
                failureReason,
                *keys(lease),
            )
        owned(lease, updated)
    }

    private fun keys(lease: OpsRecoveryLease): Array<Any> = arrayOf(lease.jobId, lease.owner)

    private fun owned(
        lease: OpsRecoveryLease,
        updated: Int,
    ) {
        if (updated != 1) throw OpsRecoveryOwnershipLostException(lease.jobId)
    }

    companion object {
        private const val DB_NOW = "localtimestamp(6)"
        private const val ERROR_TYPE_MAX = 80
        private const val CLAIMABLE =
            "(status in ('PENDING', 'WAITING_DEPENDENCY') and next_attempt_at <= $DB_NOW) " +
                "or (status = 'RUNNING' and lease_until < $DB_NOW)"
        private const val OWNED = "id = ? and owner = ? and status = 'RUNNING' and lease_until > $DB_NOW"
    }
}
