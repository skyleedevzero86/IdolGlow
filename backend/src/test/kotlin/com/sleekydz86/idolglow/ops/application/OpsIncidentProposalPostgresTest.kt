package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.llm.LlmRequest
import com.sleekydz86.idolglow.global.llm.LlmResult
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.mockk.every
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("가짜 LLM 으로 본 장애 분석과 복구 제안")
class OpsIncidentProposalPostgresTest : OpsIncidentPostgresSupport() {
    @DisplayName("정상 분석이면 AI 원인과 제안이 남고, 서버 이름으로 REQUESTED 요청만 만든다")
    @Test
    fun normalAnalysisCreatesRequestOnly() {
        // given
        val first = deadLetter()
        val second = deadLetter()

        // when
        val (incidentId, requestId) = proposedIncident(first, second)

        // then
        assertEquals("PROPOSED", incidentStatus(incidentId))
        assertEquals("fake-llm", text("select analysis_provider from ops_incident where id = ?", incidentId))
        assertEquals("REQUESTED", text("select status from ops_change_request where id = ?", requestId))
        assertEquals("ops-ai", text("select requested_by from ops_change_request where id = ?", requestId))
        val kind = text("select requested_by_kind from ops_change_request where id = ?", requestId)
        assertEquals(OpsActorKind.AGENT.name, kind)
        val payload = text("select payload from ops_change_request where id = ?", requestId)
        assertEquals(listOf(first, second), rules.idsOf(payload))
        assertEquals(0, count("select count(*) from ops_recovery_job where incident_id = ?", incidentId))
        assertEquals(1, events(incidentId, "EVIDENCE"))
        verify(exactly = 0) { deadLetterService.reprocess(any()) }
    }

    @DisplayName("이미 처리된 실패 건이나 근거 밖 번호를 고른 제안은 버리고 요청을 만들지 않는다")
    @Test
    fun invalidProposalIsDropped() {
        // given
        val pending = deadLetter()
        val processed = deadLetter(reprocessed = true)
        every { dependencyProbe.searchEngineReady() } returns false
        llmProposes(processed)
        val incidentId = incident()

        // when
        proposalService.analyze(incidentId)

        // then
        assertEquals("OPEN", incidentStatus(incidentId))
        assertEquals("IDS_NOT_PENDING", text("select no_proposal_reason from ops_incident where id = ?", incidentId))
        assertEquals(0, count("select count(*) from ops_change_request where target = ?", "incident:$incidentId"))
        assertTrue(pending > 0)
    }

    @DisplayName("LLM 이 실패하면 제안 없음 LLM_UNAVAILABLE 로 남고 운영 변경은 하나도 생기지 않는다")
    @Test
    fun llmFailureMakesNoChange() {
        // given
        deadLetter()
        every { dependencyProbe.searchEngineReady() } returns false
        every { llmGateway.complete(any()) } returns null
        val incidentId = incident()

        // when
        proposalService.analyze(incidentId)

        // then
        assertEquals("OPEN", incidentStatus(incidentId))
        assertEquals("LLM_UNAVAILABLE", text("select no_proposal_reason from ops_incident where id = ?", incidentId))
        assertEquals(0, count("select count(*) from ops_change_request where target = ?", "incident:$incidentId"))
        assertEquals(1, events(incidentId, "NO_PROPOSAL"))
    }

    @DisplayName("LLM 요청에는 외부 공급자 금지 표시가 붙고 실패 건 본문·비밀값이 들어가지 않는다")
    @Test
    fun promptCarriesNoPayloadOrSecret() {
        // given
        val id = deadLetter()
        val leaking = "token=leak-me admin@idolglow.test"
        jdbcTemplate.update("update archive_dead_letter set error_type = ? where id = ?", leaking, id)
        every { dependencyProbe.searchEngineReady() } returns false
        val request = slot<LlmRequest>()
        every { llmGateway.complete(capture(request)) } returns LlmResult("not json", "fake-llm", 1)
        val incidentId = incident()

        // when
        proposalService.analyze(incidentId)

        // then
        assertTrue(request.captured.privateInput)
        listOf("payload-must-not-leak", "leak-me", "admin@idolglow.test").forEach {
            assertFalse(request.captured.userPrompt.contains(it), it)
        }
        assertEquals("INVALID_JSON", text("select no_proposal_reason from ops_incident where id = ?", incidentId))
    }

    @DisplayName("승인 전 적용은 거절되고 실행 작업과 재처리가 생기지 않는다")
    @Test
    fun applyWithoutApprovalIsRejected() {
        // given
        val (incidentId, requestId) = proposedIncident(deadLetter())
        authenticate(user(UserRole.OPERATOR))

        // when
        val error = runCatching { opsChangeCommandService.apply(requestId) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalStateException || error is IllegalArgumentException, error.toString())
        assertEquals("REQUESTED", text("select status from ops_change_request where id = ?", requestId))
        assertEquals("PROPOSED", incidentStatus(incidentId))
        assertEquals(0, count("select count(*) from ops_recovery_job where incident_id = ?", incidentId))
    }

    @DisplayName("운영자는 승인하지 못하고, 승인자는 적용하지 못한다")
    @Test
    fun rolesAreSeparated() {
        // given
        val (_, requestId) = proposedIncident(deadLetter())

        // when
        authenticate(user(UserRole.OPERATOR))
        val operatorApprove =
            assertThrows(IllegalArgumentException::class.java) { opsChangeCommandService.approve(requestId) }
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(requestId)
        val approverApply =
            assertThrows(IllegalArgumentException::class.java) { opsChangeCommandService.apply(requestId) }

        // then
        assertTrue(operatorApprove.message!!.contains("권한"))
        assertTrue(approverApply.message!!.contains("권한"))
        assertEquals("APPROVED", text("select status from ops_change_request where id = ?", requestId))
    }

    @DisplayName("거절된 제안은 장애 기록을 다시 OPEN 으로 돌린다")
    @Test
    fun rejectedProposalReopens() {
        // given
        val (incidentId, requestId) = proposedIncident(deadLetter())
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.reject(requestId)

        // when
        val reopened = reopener.reopenRejected()

        // then
        assertEquals(1, reopened)
        assertEquals("OPEN", incidentStatus(incidentId))
        assertEquals(1, events(incidentId, "REOPENED"))
    }

    @DisplayName("같은 장애 기록에 열린 요청이 있으면 수동 요청도 만들 수 없다")
    @Test
    fun secondOpenRequestIsRejected() {
        // given
        val id = deadLetter()
        val (incidentId, _) = proposedIncident(id)
        authenticate(user(UserRole.OPERATOR))
        val command =
            OpsChangeCommand(
                type = "ARCHIVE_DEAD_LETTER_REPROCESS",
                target = "incident:$incidentId",
                payload = """{"deadLetterIds":[$id]}""",
                kind = OpsActorKind.USER,
                agentName = null,
            )

        // when
        val error = runCatching { opsChangeCommandService.request(command) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalStateException || error is IllegalArgumentException, error.toString())
        assertEquals(1, count("select count(*) from ops_change_request where target = ?", "incident:$incidentId"))
    }
}
