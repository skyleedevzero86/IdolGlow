package com.sleekydz86.idolglow.ops.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetter
import com.sleekydz86.idolglow.global.llm.LlmGateway
import com.sleekydz86.idolglow.global.llm.LlmResult
import com.sleekydz86.idolglow.ops.application.incident.GrafanaAlert
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentAnalysisLauncher
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentProposalService
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveTxService
import com.sleekydz86.idolglow.ops.application.port.OpsDependencyProbe
import com.sleekydz86.idolglow.ops.application.recovery.DeadLetterProposalRules
import com.sleekydz86.idolglow.ops.application.recovery.OpsIncidentReopener
import com.sleekydz86.idolglow.ops.application.recovery.OpsRecoveryRunner
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDateTime
import java.util.UUID

abstract class OpsIncidentPostgresSupport : PostgresIntegrationTest() {
    @MockkBean protected lateinit var llmGateway: LlmGateway

    @MockkBean protected lateinit var dependencyProbe: OpsDependencyProbe

    @MockkBean protected lateinit var deadLetterService: ArchiveDeadLetterService

    @MockkBean(relaxed = true) protected lateinit var analysisLauncher: OpsIncidentAnalysisLauncher

    @MockkBean(relaxed = true) protected lateinit var recoveryRunner: OpsRecoveryRunner

    @Autowired protected lateinit var jdbcTemplate: JdbcTemplate

    @Autowired protected lateinit var userJpaRepository: UserJpaRepository

    @Autowired protected lateinit var archiveDeadLetterPort: ArchiveDeadLetterPort

    @Autowired protected lateinit var receiveTxService: OpsIncidentReceiveTxService

    @Autowired protected lateinit var proposalService: OpsIncidentProposalService

    @Autowired protected lateinit var opsChangeCommandService: OpsChangeCommandService

    @Autowired protected lateinit var rules: DeadLetterProposalRules

    @Autowired protected lateinit var reopener: OpsIncidentReopener

    @AfterEach
    fun clearSecurity() {
        SecurityContextHolder.clearContext()
    }

    protected fun user(role: UserRole): User {
        val token = UUID.randomUUID().toString().replace("-", "").take(8)
        return userJpaRepository.save(User.of("opsai$token@test.com", "a$token", role))
    }

    protected fun authenticate(actor: User) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                actor.id.toString(),
                "",
                listOf(SimpleGrantedAuthority("ROLE_${actor.role.name}")),
            )
    }

    protected fun deadLetter(reprocessed: Boolean = false): Long =
        archiveDeadLetterPort
            .save(
                ArchiveDeadLetter(
                    consumerName = "archive-search-index",
                    eventId = UUID.randomUUID().toString(),
                    payload = "{\"secret\":\"payload-must-not-leak\"}",
                    errorType = "java.lang.IllegalStateException",
                    failedAt = LocalDateTime.now(),
                    reprocessedAt = if (reprocessed) LocalDateTime.now() else null,
                ),
            ).id

    protected fun incident(fingerprint: String = UUID.randomUUID().toString().take(16)): Long =
        receiveTxService.create(alert(fingerprint), LocalDateTime.now()).id

    protected fun alert(
        fingerprint: String,
        firing: Boolean = true,
    ): GrafanaAlert =
        GrafanaAlert(
            firing = firing,
            ruleUid = "idolglow-dead-letter-pending",
            project = "idolglow",
            alertName = "IdolGlow 다시 처리 대기 실패",
            fingerprint = fingerprint,
            startsAt = LocalDateTime.of(2026, 12, 22, 13, 17, 20),
            endsAt = if (firing) null else LocalDateTime.of(2026, 12, 22, 14, 0),
        )

    protected fun llmProposes(vararg ids: Long) {
        every { llmGateway.complete(any()) } returns
            LlmResult(
                """{"cause":"검색 엔진 연결 실패로 색인 반영이 멈춤","deadLetterIds":[${ids.joinToString(",")}]}""",
                "fake-llm",
                3,
            )
    }

    protected fun proposedIncident(vararg ids: Long): Pair<Long, Long> {
        every { dependencyProbe.searchEngineReady() } returns true
        llmProposes(*ids)
        val incidentId = incident()
        proposalService.analyze(incidentId)
        return incidentId to requestIdOf(incidentId)
    }

    protected fun appliedJob(vararg ids: Long): Triple<Long, Long, User> {
        val (incidentId, requestId) = proposedIncident(*ids)
        val operator = user(UserRole.OPERATOR)
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(requestId)
        authenticate(operator)
        opsChangeCommandService.apply(requestId)
        SecurityContextHolder.clearContext()
        return Triple(incidentId, jobIdOf(incidentId), operator)
    }

    protected fun markReprocessedOnCall() {
        every { deadLetterService.reprocess(any()) } answers {
            markReprocessed(firstArg<Long>())
            mockk(relaxed = true)
        }
    }

    protected fun requestIdOf(incidentId: Long): Long =
        number("select change_request_id from ops_incident where id = ?", incidentId)

    protected fun jobIdOf(incidentId: Long): Long =
        number("select recovery_job_id from ops_incident where id = ?", incidentId)

    protected fun incidentStatus(incidentId: Long): String =
        text("select status from ops_incident where id = ?", incidentId)

    protected fun markReprocessed(deadLetterId: Long) {
        jdbcTemplate.update("update archive_dead_letter set reprocessed_at = localtimestamp where id = ?", deadLetterId)
    }

    protected fun expireLease(jobId: Long) {
        val sql = "update ops_recovery_job set lease_until = localtimestamp(6) - interval '1 second' where id = ?"
        jdbcTemplate.update(sql, jobId)
    }

    protected fun events(
        incidentId: Long,
        eventType: String,
    ): Int =
        count("select count(*) from ops_incident_event where incident_id = ? and event_type = ?", incidentId, eventType)

    protected fun number(
        sql: String,
        vararg args: Any,
    ): Long = jdbcTemplate.queryForObject(sql, Long::class.java, *args)!!

    protected fun text(
        sql: String,
        vararg args: Any,
    ): String = jdbcTemplate.queryForObject(sql, String::class.java, *args)!!

    protected fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!
}
