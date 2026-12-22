package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.ops.application.port.OpsDependencyProbe
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryItemResult
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLease
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLeasePort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryOwnershipLostException
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryItemStatus
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJob
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryJobItem
import com.sleekydz86.idolglow.ops.domain.OpsRecoveryOutcome
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.UUID

@Service
class OpsRecoveryExecutor(
    private val jobPort: OpsRecoveryJobPort,
    private val leasePort: OpsRecoveryLeasePort,
    private val dependencyProbe: OpsDependencyProbe,
    private val deadLetterService: ArchiveDeadLetterService,
    private val actor: OpsRecoveryActor,
    private val verifier: OpsRecoveryVerifier,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun drain(maxJobs: Int = MAX_JOBS_PER_DRAIN) {
        repeat(maxJobs) { if (!runOnce()) return }
    }

    fun runOnce(): Boolean {
        val owner = UUID.randomUUID().toString()
        val jobId = leasePort.claimNext(owner, leaseEnd()) ?: return false
        val lease = OpsRecoveryLease(jobId, owner)
        try {
            execute(requireNotNull(jobPort.findById(jobId)), lease)
        } catch (e: OpsRecoveryOwnershipLostException) {
            log.warn("복구 실행 소유권을 잃어 멈춥니다. jobId={}", e.jobId)
        }
        return true
    }

    private fun execute(
        job: OpsRecoveryJob,
        lease: OpsRecoveryLease,
    ) {
        when {
            !actor.isAllowed(job.appliedByUserId) -> finish(job, lease, job.attempts, APPLIER_NOT_ALLOWED)
            dependencyExpired(job) -> finish(job, lease, job.attempts, DEPENDENCY_TIMEOUT)
            !dependencyProbe.searchEngineReady() ->
                leasePort.waitDependency(lease, jobPort.dbNow().plus(DEPENDENCY_RETRY))
            else -> runAttempt(job, lease)
        }
    }

    private fun runAttempt(
        job: OpsRecoveryJob,
        lease: OpsRecoveryLease,
    ) {
        actor.runAs(job.appliedByUserId) {
            jobPort.findItems(job.id).filter(::needsWork).forEach { item ->
                leasePort.renew(lease, leaseEnd())
                leasePort.recordItem(lease, reprocess(item))
            }
        }
        val attempts = job.attempts + 1
        val retryLeft = jobPort.findItems(job.id).any(::needsWork)
        if (retryLeft && attempts < MAX_ATTEMPTS) {
            leasePort.scheduleRetry(lease, attempts, jobPort.dbNow().plus(RETRY_DELAYS[attempts - 1]))
        } else {
            finish(job, lease, attempts, null)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun reprocess(item: OpsRecoveryJobItem): OpsRecoveryItemResult =
        try {
            deadLetterService.reprocess(item.deadLetterId)
            OpsRecoveryItemResult(item.id, OpsRecoveryItemStatus.PROCESSED, null, false)
        } catch (e: CustomException) {
            failureOf(item, e.getExceptionType().errorCode, e.getExceptionType())
        } catch (e: RuntimeException) {
            log.warn("실패 건 다시 처리 중 오류 deadLetterId={} error={}", item.deadLetterId, e.javaClass.simpleName)
            failureOf(item, e.javaClass.simpleName, null)
        }

    private fun failureOf(
        item: OpsRecoveryJobItem,
        errorType: String,
        type: CustomExceptionType?,
    ): OpsRecoveryItemResult =
        when (type) {
            ArchiveExceptionType.DEAD_LETTER_ALREADY_REPROCESSED ->
                OpsRecoveryItemResult(item.id, OpsRecoveryItemStatus.SKIPPED, null, false)
            ArchiveExceptionType.DEAD_LETTER_NOT_FOUND, ArchiveExceptionType.DEAD_LETTER_UNKNOWN_CONSUMER ->
                OpsRecoveryItemResult(item.id, OpsRecoveryItemStatus.FAILED, errorType, false)
            else -> OpsRecoveryItemResult(item.id, OpsRecoveryItemStatus.FAILED, errorType, true)
        }

    private fun finish(
        job: OpsRecoveryJob,
        lease: OpsRecoveryLease,
        attempts: Int,
        failureReason: String?,
    ) {
        val outcome = OpsRecoveryOutcome.of(jobPort.findItems(job.id).map { it.status })
        leasePort.finish(lease, attempts, outcome, failureReason)
        log.info("복구 실행 끝 jobId={} outcome={} reason={}", job.id, outcome, failureReason)
        verifier.verify(job.id)
    }

    private fun needsWork(item: OpsRecoveryJobItem): Boolean =
        item.status == OpsRecoveryItemStatus.PENDING || (item.status == OpsRecoveryItemStatus.FAILED && item.retryable)

    private fun dependencyExpired(job: OpsRecoveryJob): Boolean =
        job.dependencyWaitStartedAt?.let { it.plus(DEPENDENCY_LIMIT).isBefore(jobPort.dbNow()) } == true

    private fun leaseEnd() = jobPort.dbNow().plus(LEASE)

    companion object {
        const val MAX_ATTEMPTS: Int = 3
        const val APPLIER_NOT_ALLOWED: String = "APPLIER_NOT_ALLOWED"
        const val DEPENDENCY_TIMEOUT: String = "DEPENDENCY_TIMEOUT"
        private const val MAX_JOBS_PER_DRAIN = 5
        val LEASE: Duration = Duration.ofMinutes(5)
        private val DEPENDENCY_RETRY: Duration = Duration.ofSeconds(30)
        private val DEPENDENCY_LIMIT: Duration = Duration.ofHours(24)
        private val RETRY_DELAYS: List<Duration> = listOf(Duration.ofMinutes(1), Duration.ofMinutes(5))
    }
}
