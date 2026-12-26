package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.global.llm.LlmGateway
import com.sleekydz86.idolglow.global.llm.LlmRequest
import com.sleekydz86.idolglow.global.llm.LlmResult
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.concurrent.Executors

@DisplayName("가짜 LLM 으로 본 장애 분석 호출")
class OpsIncidentAnalyzerTest {
    private val gateway = mockk<LlmGateway>()
    private val executor = Executors.newFixedThreadPool(2)
    private val analyzer = OpsIncidentAnalyzer(gateway, ObjectMapper(), executor, TIMEOUT_MILLIS)
    private val masker = EvidenceMasker()
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 22, 15, 0)

    @DisplayName("LLM 이 답하면 글과 공급자를 그대로 넘긴다")
    @Test
    fun returnsText() {
        // given
        every { gateway.complete(any()) } returns LlmResult("""{"cause":"원인","deadLetterIds":[3]}""", "fake", 5)

        // when
        val answer = analyzer.ask(evidence("java.lang.IllegalStateException"))

        // then
        assertEquals(LlmAnswer.Text("""{"cause":"원인","deadLetterIds":[3]}""", "fake"), answer)
    }

    @DisplayName("LLM 연결이 없거나 실패해 null 이면 LLM_UNAVAILABLE")
    @Test
    fun nullIsUnavailable() {
        // given
        every { gateway.complete(any()) } returns null

        // when
        val answer = analyzer.ask(evidence(null))

        // then
        assertEquals(LlmAnswer.Failed(OpsNoProposalReason.LLM_UNAVAILABLE), answer)
    }

    @DisplayName("LLM 호출이 예외를 던지면 LLM_UNAVAILABLE")
    @Test
    fun exceptionIsUnavailable() {
        // given
        every { gateway.complete(any()) } throws IllegalStateException("연결 거부")

        // when
        val answer = analyzer.ask(evidence(null))

        // then
        assertEquals(LlmAnswer.Failed(OpsNoProposalReason.LLM_UNAVAILABLE), answer)
    }

    @DisplayName("정해진 시간 안에 답하지 않으면 LLM_TIMEOUT")
    @Test
    fun slowAnswerTimesOut() {
        // given
        every { gateway.complete(any()) } answers {
            Thread.sleep(TIMEOUT_MILLIS * 10)
            LlmResult("{}", "fake", 1)
        }

        // when
        val answer = analyzer.ask(evidence(null))

        // then
        assertEquals(LlmAnswer.Failed(OpsNoProposalReason.LLM_TIMEOUT), answer)
    }

    @DisplayName("답을 기다리던 스레드가 끊기면 AI 실패가 아니라 중단으로 돌려주고 끊김 표시를 남긴다")
    @Test
    fun interruptedWaitIsNotFailure() {
        // given
        every { gateway.complete(any()) } answers {
            Thread.sleep(TIMEOUT_MILLIS * 10)
            null
        }

        // when
        Thread.currentThread().interrupt()
        val answer = analyzer.ask(evidence(null))
        val stillInterrupted = Thread.interrupted()

        // then
        assertEquals(LlmAnswer.Interrupted, answer)
        assertTrue(stillInterrupted)
    }

    @DisplayName("요청은 외부 공급자 금지 표시를 달고, 가린 근거만 담는다")
    @Test
    fun requestCarriesOnlyMaskedEvidence() {
        // given
        val request = slot<LlmRequest>()
        every { gateway.complete(capture(request)) } returns null
        val errorType = masker.mask("실패 admin@idolglow.test Bearer abc.def token=zzz")

        // when
        analyzer.ask(evidence(errorType))

        // then
        assertTrue(request.captured.privateInput)
        assertEquals(OpsIncidentAnalyzer.FEATURE, request.captured.feature)
        listOf("admin@idolglow.test", "abc.def", "zzz", "payload").forEach {
            assertFalse(request.captured.userPrompt.contains(it), it)
        }
        assertTrue(request.captured.userPrompt.contains(EvidenceMasker.MASK))
    }

    private fun evidence(errorType: String?): IncidentEvidence =
        IncidentEvidence(
            collectedAt = now,
            items = listOf(IncidentEvidenceItem(EvidenceSource.DB, "archive.deadLetter.pending", "1", now)),
            pendingDeadLetters = listOf(IncidentDeadLetterEvidence(3L, "archive-search-index", errorType, now)),
        )

    companion object {
        private const val TIMEOUT_MILLIS = 100L
    }
}
