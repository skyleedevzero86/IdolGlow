package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import tools.jackson.databind.ObjectMapper

@DisplayName("AI 복구 제안 검사")
class OpsProposalParserTest {

    private val parser = OpsProposalParser(ObjectMapper())
    private val pending: Set<Long> = (1L..12L).toSet()

    @DisplayName("근거 안 대기 건 1~10개를 고른 제안은 통과한다")
    @Test
    fun acceptsValidProposal() {
        // given
        val text = """{"cause":" 검색 엔진 연결 실패로 색인 반영이 멈춤 ","deadLetterIds":[3,4]}"""

        // when
        val decision = parser.parse(text, pending, setOf(9L))

        // then
        assertEquals(ProposalDecision.Proposal("검색 엔진 연결 실패로 색인 반영이 멈춤", listOf(3L, 4L)), decision)
    }

    @DisplayName("잘못된 제안은 한 가지씩 어겨도 각각 버린다")
    @ParameterizedTest(name = "{1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "not json|INVALID_JSON",
            "[1,2]|INVALID_JSON",
            "{\"cause\":\"원인\",\"deadLetterIds\":[1],\"action\":\"restart\"}|UNKNOWN_FIELD",
            "{\"cause\":\"원인\"}|UNKNOWN_FIELD",
            "{\"cause\":\"   \",\"deadLetterIds\":[1]}|CAUSE_EMPTY",
            "{\"cause\":7,\"deadLetterIds\":[1]}|CAUSE_EMPTY",
            "{\"cause\":\"원인\",\"deadLetterIds\":\"1\"}|INVALID_JSON",
            "{\"cause\":\"원인\",\"deadLetterIds\":[1.5]}|INVALID_JSON",
            "{\"cause\":\"원인\",\"deadLetterIds\":[]}|IDS_SIZE",
            "{\"cause\":\"원인\",\"deadLetterIds\":[1,2,3,4,5,6,7,8,9,10,11]}|IDS_SIZE",
            "{\"cause\":\"원인\",\"deadLetterIds\":[1,1]}|IDS_DUPLICATE",
            "{\"cause\":\"원인\",\"deadLetterIds\":[99]}|IDS_NOT_PENDING",
            "{\"cause\":\"원인\",\"deadLetterIds\":[9]}|IDS_IN_PROGRESS",
        ],
    )
    fun rejectsInvalidProposal(
        text: String,
        expected: OpsNoProposalReason,
    ) {
        // given
        val active = setOf(9L)

        // when
        val decision = parser.parse(text, pending, active)

        // then
        assertTrue(decision is ProposalDecision.Rejected, decision.toString())
        assertEquals(expected, (decision as ProposalDecision.Rejected).reason)
    }

    @DisplayName("대상 10개는 받는다(10 포함)")
    @Test
    fun acceptsTenIds() {
        // given
        val text = """{"cause":"원인","deadLetterIds":[1,2,3,4,5,6,7,8,9,10]}"""

        // when
        val decision = parser.parse(text, pending, emptySet())

        // then
        assertEquals(10, (decision as ProposalDecision.Proposal).deadLetterIds.size)
    }

    @DisplayName("원인 요약은 코드 포인트 1000자에서 자른다(1000 포함)")
    @Test
    fun truncatesCauseByCodePoints() {
        // given
        val exactly = "🔍".repeat(1000)
        val over = "가".repeat(999) + "🔍🔍"

        // when
        val kept = proposalOf(exactly)
        val cut = proposalOf(over)

        // then
        assertEquals(1000, kept.cause.codePointCount(0, kept.cause.length))
        assertEquals("가".repeat(999) + "🔍", cut.cause)
    }

    private fun proposalOf(cause: String): ProposalDecision.Proposal =
        parser.parse("{\"cause\":\"$cause\",\"deadLetterIds\":[1]}", pending, emptySet()) as ProposalDecision.Proposal
}
