package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLease
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryLeasePort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryOwnershipLostException
import com.sleekydz86.idolglow.ops.application.recovery.OpsRecoveryExecutor
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("승인된 복구 실행과 복구 확인")
class OpsRecoveryRunnerPostgresTest : OpsIncidentPostgresSupport() {
    @Autowired private lateinit var executor: OpsRecoveryExecutor

    @Autowired private lateinit var jobPort: OpsRecoveryJobPort

    @Autowired private lateinit var leasePort: OpsRecoveryLeasePort

    @BeforeEach
    fun finishLeftoverJobs() {
        jdbcTemplate.update(
            "update ops_recovery_job set status = 'FINISHED', outcome = 'FAILED', failure_reason = 'TEST_RESET' " +
                "where status <> 'FINISHED'",
        )
    }

    @DisplayName("적용하면 실행 작업만 생기고 재처리는 실행기가 돌 때까지 하지 않는다")
    @Test
    fun applyQueuesJobOnly() {
        // given
        val id = deadLetter()

        // when
        val (incidentId, jobId, _) = appliedJob(id)

        // then
        assertEquals("EXECUTING", incidentStatus(incidentId))
        assertEquals("PENDING", jobStatus(jobId))
        val pending = count("select count(*) from ops_recovery_job_item where job_id = ? and status = 'PENDING'", jobId)
        assertEquals(1, pending)
        verify(exactly = 0) { deadLetterService.reprocess(any()) }
    }

    @DisplayName("검색 엔진이 안 살아 있으면 재처리하지 않고 WAITING_DEPENDENCY 로 기다린다")
    @Test
    fun waitsForSearchEngine() {
        // given
        val (incidentId, jobId, _) = appliedJob(deadLetter())
        every { dependencyProbe.searchEngineReady() } returns false

        // when
        executor.runOnce()

        // then
        assertEquals("WAITING_DEPENDENCY", jobStatus(jobId))
        assertEquals("EXECUTING", incidentStatus(incidentId))
        val waitStartedAt =
            jdbcTemplate.queryForObject(
                "select dependency_wait_started_at from ops_recovery_job where id = ?",
                Any::class.java,
                jobId,
            )
        assertNotNull(waitStartedAt)
        verify(exactly = 0) { deadLetterService.reprocess(any()) }
    }

    @DisplayName("살아나면 적용한 관리자 이름으로, 트랜잭션·행 잠금 없이 재처리하고, 모두 끝나면 SUCCEEDED·VERIFIED·RESOLVED")
    @Test
    fun succeedsAndResolves() {
        // given
        val first = deadLetter()
        val second = deadLetter()
        val (incidentId, jobId, operator) = appliedJob(first, second)
        val actors = CopyOnWriteArrayList<String>()
        val lockFree = CopyOnWriteArrayList<Boolean>()
        every { deadLetterService.reprocess(any()) } answers {
            actors += SecurityContextHolder.getContext().authentication?.name.orEmpty()
            val outsideTransaction = !TransactionSynchronizationManager.isActualTransactionActive()
            lockFree += outsideTransaction && rowsUnlocked(incidentId, jobId)
            markReprocessed(firstArg<Long>())
            mockk(relaxed = true)
        }

        // when
        executor.runOnce()

        // then
        assertEquals(listOf(operator.id.toString(), operator.id.toString()), actors)
        assertEquals(listOf(true, true), lockFree)
        assertNull(SecurityContextHolder.getContext().authentication)
        assertEquals("FINISHED", jobStatus(jobId))
        assertEquals("SUCCEEDED", text("select outcome from ops_recovery_job where id = ?", jobId))
        assertEquals("VERIFIED", text("select verify_result from ops_incident where id = ?", incidentId))
        assertEquals("RESOLVED", incidentStatus(incidentId))
    }

    @DisplayName("이미 처리된 건은 SKIPPED 로 세고 성공으로 본다")
    @Test
    fun alreadyReprocessedIsSkipped() {
        // given
        val id = deadLetter()
        val (incidentId, jobId, _) = appliedJob(id)
        every { deadLetterService.reprocess(id) } answers {
            jdbcTemplate.update("update archive_dead_letter set reprocessed_at = localtimestamp where id = ?", id)
            throw CustomException(ArchiveExceptionType.DEAD_LETTER_ALREADY_REPROCESSED)
        }

        // when
        executor.runOnce()

        // then
        assertEquals("SKIPPED", text("select status from ops_recovery_job_item where job_id = ?", jobId))
        assertEquals("SUCCEEDED", text("select outcome from ops_recovery_job where id = ?", jobId))
        assertEquals("RESOLVED", incidentStatus(incidentId))
    }

    @DisplayName("일부만 성공하면 세 번까지 다시 해 보고 PARTIAL 로 끝내며 장애 기록은 닫지 않는다")
    @Test
    fun partialSuccessKeepsIncidentOpen() {
        // given
        val good = deadLetter()
        val bad = deadLetter()
        val (incidentId, jobId, _) = appliedJob(good, bad)
        every { deadLetterService.reprocess(good) } answers {
            jdbcTemplate.update("update archive_dead_letter set reprocessed_at = localtimestamp where id = ?", good)
            mockk(relaxed = true)
        }
        val failure = CustomException(ArchiveExceptionType.DEAD_LETTER_REPROCESS_FAILED)
        every { deadLetterService.reprocess(bad) } throws failure

        // when
        repeat(OpsRecoveryExecutor.MAX_ATTEMPTS) {
            executor.runOnce()
            jdbcTemplate.update("update ops_recovery_job set next_attempt_at = localtimestamp(6) where id = ?", jobId)
        }

        // then
        assertEquals("FINISHED", jobStatus(jobId))
        assertEquals(3, count("select attempts from ops_recovery_job where id = ?", jobId))
        assertEquals("PARTIAL", text("select outcome from ops_recovery_job where id = ?", jobId))
        assertEquals("VERIFY_FAILED", text("select verify_result from ops_incident where id = ?", incidentId))
        assertEquals("OPEN", incidentStatus(incidentId))
        verify(exactly = 1) { deadLetterService.reprocess(good) }
        verify(exactly = 3) { deadLetterService.reprocess(bad) }
    }

    @DisplayName("없는 실패 건처럼 다시 해도 소용없는 오류는 다시 시도하지 않는다")
    @Test
    fun nonRetryableFailureIsNotRetried() {
        // given
        val id = deadLetter()
        val (incidentId, jobId, _) = appliedJob(id)
        every { deadLetterService.reprocess(id) } throws CustomException(ArchiveExceptionType.DEAD_LETTER_NOT_FOUND)

        // when
        executor.runOnce()

        // then
        assertEquals("FINISHED", jobStatus(jobId))
        assertEquals("FAILED", text("select outcome from ops_recovery_job where id = ?", jobId))
        assertEquals("OPEN", incidentStatus(incidentId))
        verify(exactly = 1) { deadLetterService.reprocess(id) }
    }

    @DisplayName("적용한 관리자가 정지되면 재처리하지 않고 APPLIER_NOT_ALLOWED 로 끝낸다")
    @Test
    fun suspendedApplierStops() {
        // given
        val (incidentId, jobId, operator) = appliedJob(deadLetter())
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", operator.id)

        // when
        executor.runOnce()

        // then
        val reason = text("select failure_reason from ops_recovery_job where id = ?", jobId)
        assertEquals(OpsRecoveryExecutor.APPLIER_NOT_ALLOWED, reason)
        assertEquals("OPEN", incidentStatus(incidentId))
        verify(exactly = 0) { deadLetterService.reprocess(any()) }
    }

    @DisplayName("실행기 8개가 동시에 가져가도 한 작업은 한 실행기만 맡고 실패 건마다 한 번만 재처리한다")
    @Test
    fun concurrentRunnersClaimOnce() {
        // given
        val ids = longArrayOf(deadLetter(), deadLetter(), deadLetter())
        val (_, jobId, _) = appliedJob(*ids)
        markReprocessedOnCall()
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)

        // when
        val futures = (1..THREADS).map { pool.submit<Boolean> { start.await(); executor.runOnce() } }
        start.countDown()
        val claimed = futures.count { it.get(60, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals("FINISHED", jobStatus(jobId))
        assertEquals(true, claimed >= 1)
        ids.forEach { id -> verify(exactly = 1) { deadLetterService.reprocess(id) } }
    }

    @DisplayName("임대가 끝난 실행기는 다른 실행기가 가져간 뒤 아무것도 쓰지 못한다")
    @Test
    fun expiredLeaseIsFenced() {
        // given
        val (_, jobId, _) = appliedJob(deadLetter())
        val ownerA = "runner-a"
        assertEquals(jobId, leasePort.claimNext(ownerA, jobPort.dbNow().plusMinutes(5)))
        expireLease(jobId)
        assertEquals(jobId, leasePort.claimNext("runner-b", jobPort.dbNow().plusMinutes(5)))

        // when
        val renew = assertThrows(OpsRecoveryOwnershipLostException::class.java) {
            leasePort.renew(OpsRecoveryLease(jobId, ownerA), jobPort.dbNow().plusMinutes(5))
        }

        // then
        assertEquals(jobId, renew.jobId)
        assertEquals("runner-b", text("select owner from ops_recovery_job where id = ?", jobId))
    }

    @DisplayName("재처리 중에 다른 실행기가 작업을 가져가면 앞 실행기는 결과를 쓰지 않고 조용히 멈춘다")
    @Test
    fun stolenLeaseStopsQuietly() {
        // given
        val id = deadLetter()
        val (incidentId, jobId, _) = appliedJob(id)
        every { deadLetterService.reprocess(id) } answers {
            expireLease(jobId)
            leasePort.claimNext("runner-b", jobPort.dbNow().plusMinutes(5))
            mockk(relaxed = true)
        }

        // when
        val claimed = executor.runOnce()

        // then
        assertEquals(true, claimed)
        assertEquals("runner-b", text("select owner from ops_recovery_job where id = ?", jobId))
        assertEquals("RUNNING", jobStatus(jobId))
        assertEquals("PENDING", text("select status from ops_recovery_job_item where job_id = ?", jobId))
        assertEquals("EXECUTING", incidentStatus(incidentId))
    }

    @DisplayName("서버가 실행 중에 꺼져 임대만 남은 작업은 다시 가져가 이어서 끝낸다")
    @Test
    fun restartResumesExpiredJob() {
        // given
        val (incidentId, jobId, _) = appliedJob(deadLetter())
        leasePort.claimNext("crashed-server", jobPort.dbNow().plusMinutes(5))
        expireLease(jobId)
        markReprocessedOnCall()

        // when
        executor.runOnce()

        // then
        assertEquals("FINISHED", jobStatus(jobId))
        assertEquals("RESOLVED", incidentStatus(incidentId))
    }

    @DisplayName("먼저 골라 둔 작업이라도 그사이 다른 실행기가 가져갔거나 끝났으면 가져갈 수 없다")
    @Test
    fun staleCandidateIsNotClaimed() {
        // given
        val (_, runningJobId, _) = appliedJob(deadLetter())
        leasePort.claimNext("runner-a", jobPort.dbNow().plusMinutes(5))
        val (_, finishedJobId, _) = appliedJob(deadLetter())
        val finish = "update ops_recovery_job set status = 'FINISHED', outcome = 'FAILED' where id = ?"
        jdbcTemplate.update(finish, finishedJobId)

        // when
        val running = leasePort.tryClaim(runningJobId, "runner-b", jobPort.dbNow().plusMinutes(5))
        val finished = leasePort.tryClaim(finishedJobId, "runner-b", jobPort.dbNow().plusMinutes(5))

        // then
        assertEquals(false, running)
        assertEquals(false, finished)
        assertEquals("runner-a", text("select owner from ops_recovery_job where id = ?", runningJobId))
        assertEquals("FINISHED", jobStatus(finishedJobId))
    }

    @DisplayName("임대가 살아 있는 실행 중 작업은 다른 실행기가 가져가지 않는다")
    @Test
    fun liveLeaseIsNotClaimed() {
        // given
        val (_, jobId, _) = appliedJob(deadLetter())
        leasePort.claimNext("runner-a", jobPort.dbNow().plusMinutes(5))

        // when
        val claimed = leasePort.claimNext("runner-b", jobPort.dbNow().plusMinutes(5))

        // then
        assertNull(claimed)
        assertEquals("runner-a", text("select owner from ops_recovery_job where id = ?", jobId))
    }

    @DisplayName("같은 요청을 두 번 적용하면 두 번째는 거절되고 실행 작업은 하나다")
    @Test
    fun secondApplyIsRejected() {
        // given
        val (incidentId, _, operator) = appliedJob(deadLetter())
        val requestId = requestIdOf(incidentId)
        authenticate(operator)

        // when
        val error = runCatching { opsChangeCommandService.apply(requestId) }.exceptionOrNull()

        // then
        assertEquals(true, error is IllegalStateException || error is IllegalArgumentException)
        assertEquals(1, count("select count(*) from ops_recovery_job where change_request_id = ?", requestId))
    }

    private fun rowsUnlocked(
        incidentId: Long,
        jobId: Long,
    ): Boolean {
        val probe = Executors.newSingleThreadExecutor()
        return try {
            probe
                .submit<Boolean> {
                    runCatching {
                        jdbcTemplate.queryForList(LOCK_INCIDENT, incidentId)
                        jdbcTemplate.queryForList(LOCK_JOB, jobId)
                    }.isSuccess
                }.get(10, TimeUnit.SECONDS)
        } finally {
            probe.shutdown()
        }
    }

    private fun jobStatus(jobId: Long): String = text("select status from ops_recovery_job where id = ?", jobId)

    companion object {
        private const val THREADS = 8
        private const val LOCK_INCIDENT = "select id from ops_incident where id = ? for update nowait"
        private const val LOCK_JOB = "select id from ops_recovery_job where id = ? for update nowait"
    }
}
