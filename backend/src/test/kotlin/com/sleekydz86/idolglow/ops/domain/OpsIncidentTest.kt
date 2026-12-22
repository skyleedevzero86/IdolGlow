package com.sleekydz86.idolglow.ops.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

@DisplayName("운영 장애 기록 상태 전이")
class OpsIncidentTest {
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 22, 15, 0)

    @DisplayName("제안하면 PROPOSED 가 되고 요청 번호와 대상 실패 건이 남는다")
    @Test
    fun proposeMovesToProposed() {
        // given
        val incident = incident()

        // when
        incident.propose(OpsIncidentAnalysis("원인", "local", now), listOf(3L, 4L), 9L)

        // then
        assertEquals(OpsIncidentStatus.PROPOSED, incident.status)
        assertEquals(9L, incident.changeRequestId)
        assertEquals(listOf(3L, 4L), incident.proposedIds())
        assertNull(incident.noProposalReason)
    }

    @DisplayName("제안 없음은 상태를 OPEN 그대로 두고 사유만 남긴다")
    @Test
    fun noProposalKeepsOpen() {
        // given
        val incident = incident()

        // when
        incident.markNoProposal(OpsIncidentAnalysis(null, null, now), OpsNoProposalReason.LLM_TIMEOUT)

        // then
        assertEquals(OpsIncidentStatus.OPEN, incident.status)
        assertEquals(OpsNoProposalReason.LLM_TIMEOUT, incident.noProposalReason)
        assertNull(incident.changeRequestId)
    }

    @DisplayName("복구 확인이 VERIFIED 면 RESOLVED 로 닫힌다")
    @Test
    fun verifiedResolves() {
        // given
        val incident = executing()

        // when
        incident.finishVerification(OpsVerifyResult.VERIFIED, now)

        // then
        assertEquals(OpsIncidentStatus.RESOLVED, incident.status)
        assertEquals(OpsVerifyResult.VERIFIED, incident.verifyResult)
    }

    @DisplayName("복구 확인에 실패하면 장애 기록은 닫히지 않고 OPEN 으로 돌아간다")
    @Test
    fun verifyFailedReopens() {
        // given
        val incident = executing()

        // when
        incident.finishVerification(OpsVerifyResult.VERIFY_FAILED, now)

        // then
        assertEquals(OpsIncidentStatus.OPEN, incident.status)
        assertEquals(OpsVerifyResult.VERIFY_FAILED, incident.verifyResult)
    }

    @DisplayName("닫힌 장애 기록은 다시 제안하거나 실행하거나 열 수 없다")
    @Test
    fun resolvedIsFinal() {
        // given
        val incident = executing().also { it.finishVerification(OpsVerifyResult.VERIFIED, now) }

        // when
        val propose = runCatching { incident.propose(OpsIncidentAnalysis("원인", null, now), listOf(1L), 2L) }
        val start = runCatching { incident.startExecution(5L, 2L, listOf(1L)) }
        val reopen = runCatching { incident.reopen() }

        // then
        assertTrue(propose.exceptionOrNull() is IllegalStateException)
        assertTrue(start.exceptionOrNull() is IllegalStateException)
        assertTrue(reopen.exceptionOrNull() is IllegalStateException)
        assertEquals(OpsIncidentStatus.RESOLVED, incident.status)
    }

    @DisplayName("실행 중이 아니면 복구 확인을 기록할 수 없다")
    @Test
    fun verifyRequiresExecuting() {
        // given
        val incident = incident()

        // when
        val error =
            assertThrows(IllegalStateException::class.java) {
                incident.finishVerification(OpsVerifyResult.VERIFIED, now)
            }

        // then
        assertTrue(error.message!!.contains("status=OPEN"))
        assertEquals(OpsIncidentStatus.OPEN, incident.status)
    }

    @DisplayName("거절로 다시 열린 장애 기록은 마지막 분석 뒤 10분이 지나야 다시 분석한다")
    @Test
    fun reanalyzeAfterTenMinutes() {
        // given
        val incident = incident()
        incident.markNoProposal(OpsIncidentAnalysis(null, null, now), OpsNoProposalReason.LLM_UNAVAILABLE)

        // when
        val before = incident.canAnalyze(now.plusMinutes(10).minusNanos(1_000))
        val exactly = incident.canAnalyze(now.plusMinutes(10))

        // then
        assertFalse(before)
        assertTrue(exactly)
    }

    private fun incident(): OpsIncident =
        OpsIncident(
            ruleUid = "idolglow-dead-letter-pending",
            fingerprint = "fp",
            startsAt = now,
            alertName = "경보",
            lastReceivedAt = now,
        )

    private fun executing(): OpsIncident = incident().also { it.startExecution(5L, 2L, listOf(1L)) }
}
