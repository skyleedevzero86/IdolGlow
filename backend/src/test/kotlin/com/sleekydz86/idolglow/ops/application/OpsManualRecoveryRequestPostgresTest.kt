package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentQueryService
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.core.context.SecurityContextHolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class OpsManualRecoveryRequestPostgresTest : OpsIncidentPostgresSupport() {
    @Autowired private lateinit var queryService: OpsIncidentQueryService

    @DisplayName("관리자가 수동 복구를 요청하면 같은 트랜잭션에서 장애 기록에 요청이 연결되고 승인 대기로 바뀐다")
    @Test
    fun manualRequestLinksIncident() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        authenticate(user(UserRole.OPERATOR))

        // when
        val request = opsChangeCommandService.request(manual(incidentId, id))

        // then
        assertEquals(request.id, requestIdOf(incidentId))
        assertEquals("PROPOSED", incidentStatus(incidentId))
        assertEquals(id.toString(), text("select proposed_dead_letter_ids from ops_incident where id = ?", incidentId))
        assertEquals(1, events(incidentId, "MANUAL_REQUESTED"))
    }

    @DisplayName("승인 대기 요청이 있으면 다른 관리자의 수동 요청도 막히고 요청은 한 건만 남는다")
    @Test
    fun duplicateWhileRequestedIsRejected() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        authenticate(user(UserRole.OPERATOR))
        opsChangeCommandService.request(manual(incidentId, id))
        authenticate(user(UserRole.ADMIN))

        // when
        val error = runCatching { opsChangeCommandService.request(manual(incidentId, id)) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalArgumentException, error.toString())
        assertEquals(1, requestsFor(incidentId))
    }

    @DisplayName("승인을 받고 실행을 기다리는 요청이 있으면 새 수동 요청이 막힌다")
    @Test
    fun duplicateWhileApprovedIsRejected() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        authenticate(user(UserRole.OPERATOR))
        val request = opsChangeCommandService.request(manual(incidentId, id))
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(request.id)
        authenticate(user(UserRole.OPERATOR))

        // when
        val error = runCatching { opsChangeCommandService.request(manual(incidentId, id)) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalArgumentException, error.toString())
        assertEquals(1, requestsFor(incidentId))
        assertEquals("APPROVED", text("select status from ops_change_request where id = ?", request.id))
    }

    @DisplayName("여러 관리자가 같은 장애 기록에 동시에 수동 요청을 보내도 요청은 한 건만 만들어진다")
    @Test
    fun concurrentManualRequestsCreateOne() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        val operators = List(THREADS) { user(UserRole.OPERATOR) }
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(THREADS)

        // when
        val results =
            operators.map { operator ->
                pool.submit<Boolean> {
                    authenticate(operator)
                    start.await()
                    try {
                        runCatching { opsChangeCommandService.request(manual(incidentId, id)) }.isSuccess
                    } finally {
                        SecurityContextHolder.clearContext()
                    }
                }
            }
        start.countDown()
        val succeeded = results.count { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(1, succeeded)
        assertEquals(1, requestsFor(incidentId))
        val onlyRequest = number("select id from ops_change_request where target = ?", "incident:$incidentId")
        assertEquals(onlyRequest, requestIdOf(incidentId))
    }

    @DisplayName("거절된 수동 요청은 장애 기록을 다시 열고 그 뒤 새 요청을 만들어 연결할 수 있다")
    @Test
    fun rejectedManualRequestCanBeRequestedAgain() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        authenticate(user(UserRole.OPERATOR))
        val first = opsChangeCommandService.request(manual(incidentId, id))
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.reject(first.id)
        reopener.reopenRejected()
        authenticate(user(UserRole.OPERATOR))

        // when
        val second = opsChangeCommandService.request(manual(incidentId, id))

        // then
        assertEquals(second.id, requestIdOf(incidentId))
        assertEquals("PROPOSED", incidentStatus(incidentId))
        assertEquals(2, requestsFor(incidentId))
        assertEquals("REJECTED", text("select status from ops_change_request where id = ?", first.id))
    }

    @DisplayName("연결된 수동 요청을 승인하고 적용하면 실행 작업이 생기고 장애 기록은 실행 중이 된다")
    @Test
    fun approvedManualRequestStartsExecution() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        val operator = user(UserRole.OPERATOR)
        authenticate(operator)
        val request = opsChangeCommandService.request(manual(incidentId, id))
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(request.id)
        authenticate(operator)

        // when
        opsChangeCommandService.apply(request.id)

        // then
        assertEquals("EXECUTING", incidentStatus(incidentId))
        val jobRequest = number("select change_request_id from ops_recovery_job where id = ?", jobIdOf(incidentId))
        assertEquals(request.id, jobRequest)
    }

    @DisplayName("복구를 실행하는 중에는 새 수동 요청이 막히고 요청과 실행 작업은 한 건씩만 남는다")
    @Test
    fun duplicateWhileExecutingIsRejected() {
        // given
        val id = deadLetter()
        val incidentId = incident()
        val operator = user(UserRole.OPERATOR)
        authenticate(operator)
        val request = opsChangeCommandService.request(manual(incidentId, id))
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(request.id)
        authenticate(operator)
        opsChangeCommandService.apply(request.id)

        // when
        val error = runCatching { opsChangeCommandService.request(manual(incidentId, id)) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalArgumentException, error.toString())
        assertTrue(error!!.message!!.contains("열린 장애 기록에만"), error.message)
        assertEquals(1, requestsFor(incidentId))
        assertEquals(1, count("select count(*) from ops_recovery_job where incident_id = ?", incidentId))
        assertEquals("EXECUTING", incidentStatus(incidentId))
    }

    @DisplayName("고치기 전에 만들어져 장애 기록에 연결되지 않은 열린 요청도 목록과 상세에 보인다")
    @Test
    fun unlinkedOpenRequestIsShown() {
        // given
        val incidentId = incident()
        jdbcTemplate.update(
            "insert into ops_change_request " +
                "(type, target, payload, requested_by, requested_by_kind, status, created_at, updated_at) " +
                "values ('ARCHIVE_DEAD_LETTER_REPROCESS', ?, '{\"deadLetterIds\":[1]}', '1', 'USER', " +
                "'REQUESTED', localtimestamp, localtimestamp)",
            "incident:$incidentId",
        )
        val requestId = number("select id from ops_change_request where target = ?", "incident:$incidentId")
        authenticate(user(UserRole.OPERATOR))

        // when
        val summary = queryService.list().single { it.id == incidentId }
        val detail = queryService.detail(incidentId)

        // then
        assertEquals(requestId, summary.changeRequestId)
        assertEquals("REQUESTED", summary.changeRequestStatus)
        assertEquals(requestId, detail.summary.changeRequestId)
    }

    private fun manual(
        incidentId: Long,
        vararg ids: Long,
    ): OpsChangeCommand =
        OpsChangeCommand(
            type = "ARCHIVE_DEAD_LETTER_REPROCESS",
            target = "incident:$incidentId",
            payload = """{"deadLetterIds":[${ids.joinToString(",")}]}""",
            kind = OpsActorKind.USER,
            agentName = null,
        )

    private fun requestsFor(incidentId: Long): Int =
        count("select count(*) from ops_change_request where target = ?", "incident:$incidentId")

    companion object {
        private const val THREADS = 6
    }
}
