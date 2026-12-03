package com.sleekydz86.idolglow.ops.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

@DisplayName("운영 변경 요청 승인·거절 규칙")
class OpsChangeRequestApprovalTest {
    @Test
    @DisplayName("설정이 켜져 있으면 에이전트를 부른 관리자는 승인하지 못한다")
    fun adminWhoCalledAgentCannotApproveWhenSecondApproverRequired() {
        // given
        val request = agentRequest(requestedViaUserId = 7L)

        // when
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                request.approve(7L, requireSecondApprover = true)
            }

        // then
        assertEquals(true, error.message?.contains("다른 승인자가 승인해야 합니다") == true)
        assertEquals(OpsChangeStatus.REQUESTED, request.status)
    }

    @Test
    @DisplayName("설정이 꺼져 있으면 에이전트를 부른 관리자도 승인한다")
    fun adminWhoCalledAgentCanApproveWhenSettingIsOff() {
        // given
        val request = agentRequest(requestedViaUserId = 7L)

        // when
        request.approve(7L, requireSecondApprover = false)

        // then
        assertEquals(OpsChangeStatus.APPROVED, request.status)
        assertEquals("7", request.approvedBy)
    }

    @Test
    @DisplayName("다른 관리자는 에이전트 요청을 승인한다")
    fun anotherAdminCanApproveAgentRequest() {
        // given
        val request = agentRequest(requestedViaUserId = 7L)

        // when
        request.approve(8L, requireSecondApprover = true)

        // then
        assertEquals(OpsChangeStatus.APPROVED, request.status)
    }

    @Test
    @DisplayName("부른 관리자가 비어 있는 예전 요청은 승인한다")
    fun oldRequestWithoutCallerCanBeApproved() {
        // given
        val request = agentRequest(requestedViaUserId = null)

        // when
        request.approve(7L, requireSecondApprover = true)

        // then
        assertEquals(OpsChangeStatus.APPROVED, request.status)
    }

    @Test
    @DisplayName("사용자 요청은 설정과 관계없이 본인이 승인하지 못한다")
    fun userRequesterCannotApproveOwnRequestEvenWhenSettingIsOff() {
        // given
        val request = OpsChangeRequest.open("T", "1", "{}", "7", OpsActorKind.USER, 7L)

        // when
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                request.approve(7L, requireSecondApprover = false)
            }

        // then
        assertEquals(true, error.message?.contains("자기가 만든 요청은 승인할 수 없습니다") == true)
        assertEquals(OpsChangeStatus.REQUESTED, request.status)
    }

    @Test
    @DisplayName("승인된 요청도 거절할 수 있다")
    fun approvedRequestCanBeRejected() {
        // given
        val request = agentRequest(requestedViaUserId = 7L)
        request.approve(8L)

        // when
        request.reject()

        // then
        assertEquals(OpsChangeStatus.REJECTED, request.status)
    }

    @Test
    @DisplayName("적용된 요청은 거절하지 못한다")
    fun appliedRequestCannotBeRejected() {
        // given
        val request = agentRequest(requestedViaUserId = 7L)
        request.approve(8L)
        request.markApplied("{\"blinded\":false}", LocalDateTime.now())

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { request.reject() }

        // then
        assertEquals(true, error.message?.contains("거절할 수 없는 상태입니다") == true)
        assertEquals(OpsChangeStatus.APPLIED, request.status)
    }

    private fun agentRequest(requestedViaUserId: Long?): OpsChangeRequest =
        OpsChangeRequest.open("T", "1", "{}", "content-moderation-agent", OpsActorKind.AGENT, requestedViaUserId)
}
