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

    @DisplayName("열린 장애 기록에 수동 요청을 연결하면 PROPOSED 가 되고 요청 번호와 대상 실패 건이 남는다")
    @Test
    fun manualRequestMovesToProposed() {
        // given
        val incident = incident()

        // when
        incident.requestManually(12L, listOf(7L, 6L))

        // then
        assertEquals(OpsIncidentStatus.PROPOSED, incident.status)
        assertEquals(12L, incident.changeRequestId)
        assertEquals(listOf(7L, 6L), incident.proposedIds())
    }

    @DisplayName("승인 대기나 실행 중인 장애 기록에는 수동 요청을 다시 연결할 수 없다")
    @Test
    fun manualRequestRequiresOpen() {
        // given
        val proposed = incident().also { it.requestManually(12L, listOf(7L)) }
        val running = executing()

        // when
        val again = runCatching { proposed.requestManually(13L, listOf(7L)) }
        val whileRunning = runCatching { running.requestManually(13L, listOf(1L)) }

        // then
        assertTrue(again.exceptionOrNull() is IllegalStateException)
        assertTrue(whileRunning.exceptionOrNull() is IllegalStateException)
        assertEquals(12L, proposed.changeRequestId)
        assertEquals(2L, running.changeRequestId)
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

    @DisplayName("결론이 없는 분석은 시작하고 2분이 되기 전에는 다시 시작할 수 없고 정확히 2분부터 다시 시작할 수 있다")
    @Test
    fun runningAnalysisHoldsTwoMinutes() {
        // given
        val incident = incident().also { it.recordEvidence("{}", now) }

        // when
        val before = incident.canAnalyze(now.plusMinutes(2).minusNanos(1_000))
        val exactly = incident.canAnalyze(now.plusMinutes(2))

        // then
        assertFalse(before)
        assertTrue(exactly)
    }

    @DisplayName("AI 실패 뒤 다시 시작한 분석도 2분 동안은 겹쳐 시작할 수 없다")
    @Test
    fun repeatedAnalysisHoldsTwoMinutes() {
        // given
        val incident = incident().also { it.recordEvidence("{}", now) }
        incident.markNoProposal(OpsIncidentAnalysis(null, null, now), OpsNoProposalReason.LLM_TIMEOUT)
        val restartedAt = now.plusMinutes(10)
        incident.recordEvidence("{}", restartedAt)

        // when
        val before = incident.canAnalyze(restartedAt.plusMinutes(2).minusNanos(1_000))
        val exactly = incident.canAnalyze(restartedAt.plusMinutes(2))

        // then
        assertFalse(before)
        assertTrue(exactly)
    }

    @DisplayName("결론이 난 분석은 2분이 지나도 다시 시작할 수 없고 결론 뒤 10분을 기다린다")
    @Test
    fun concludedAnalysisWaitsTenMinutes() {
        // given
        val incident = incident().also { it.recordEvidence("{}", now) }
        val concludedAt = now.plusSeconds(30)
        incident.markNoProposal(OpsIncidentAnalysis(null, null, concludedAt), OpsNoProposalReason.LLM_UNAVAILABLE)

        // when
        val afterHold = incident.canAnalyze(now.plusMinutes(2))
        val before = incident.canAnalyze(concludedAt.plusMinutes(10).minusNanos(1_000))
        val exactly = incident.canAnalyze(concludedAt.plusMinutes(10))

        // then
        assertFalse(afterHold)
        assertFalse(before)
        assertTrue(exactly)
    }

    @DisplayName("분석 결과는 저장된 시작 시각과 같은 분석의 것만 받는다")
    @Test
    fun acceptsOnlyCurrentAnalysis() {
        // given
        val restartedAt = now.plusMinutes(2)
        val incident = incident().also { it.recordEvidence("{}", now) }
        incident.recordEvidence("{}", restartedAt)

        // when
        val first = incident.isAnalysisOf(now)
        val current = incident.isAnalysisOf(restartedAt)

        // then
        assertFalse(first)
        assertTrue(current)
    }

    @DisplayName("분석 중에 수동 요청이 먼저 연결되면 그 분석의 결과는 받지 않는다")
    @Test
    fun manualRequestStopsRunningAnalysis() {
        // given
        val incident = incident().also { it.recordEvidence("{}", now) }

        // when
        incident.requestManually(12L, listOf(7L))

        // then
        assertFalse(incident.isAnalysisOf(now))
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
