package com.sleekydz86.idolglow.ops.application.port

import com.sleekydz86.idolglow.ops.domain.OpsRecoveryItemStatus
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobItem
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryOutcome
import java.time.LocalDateTime

interface OpsRecoveryJobPort {
    fun create(
        job: OpsRecoveryJob,
        deadLetterIds: List<Long>,
    ): OpsRecoveryJob

    fun findById(id: Long): OpsRecoveryJob?

    fun findItems(jobId: Long): List<OpsRecoveryJobItem>

    fun activeDeadLetterIds(): Set<Long>

    fun dbNow(): LocalDateTime
}

interface OpsRecoveryLeasePort {
    fun claimNext(
        owner: String,
        leaseUntil: LocalDateTime,
    ): Long?

    fun tryClaim(
        jobId: Long,
        owner: String,
        leaseUntil: LocalDateTime,
    ): Boolean

    fun renew(
        lease: OpsRecoveryLease,
        leaseUntil: LocalDateTime,
    )

    fun recordItem(
        lease: OpsRecoveryLease,
        result: OpsRecoveryItemResult,
    )

    fun waitDependency(
        lease: OpsRecoveryLease,
        nextAttemptAt: LocalDateTime,
    )

    fun scheduleRetry(
        lease: OpsRecoveryLease,
        attempts: Int,
        nextAttemptAt: LocalDateTime,
    )

    fun finish(
        lease: OpsRecoveryLease,
        attempts: Int,
        outcome: OpsRecoveryOutcome,
        failureReason: String?,
    )
}

data class OpsRecoveryLease(
    val jobId: Long,
    val owner: String,
)

data class OpsRecoveryItemResult(
    val itemId: Long,
    val status: OpsRecoveryItemStatus,
    val errorType: String?,
    val retryable: Boolean,
)

class OpsRecoveryOwnershipLostException(
    val jobId: Long,
) : RuntimeException("실행 작업 소유권을 잃었습니다. jobId=$jobId")
