package com.sleekydz86.idolglow.ops.infrastructure

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime

class OpsIncidentSchemaAssertions(
    private val jdbcTemplate: JdbcTemplate,
    private val fingerprint: String,
) {
    private val startsAt: LocalDateTime = LocalDateTime.of(2026, 12, 22, 13, 17, 20)

    fun duplicateAlertIsRejected() {
        insertIncident("OPEN")
        rejectedBy("uk_ops_incident_alert") { insertIncident("OPEN") }
        assertEquals(1, count("select count(*) from ops_incident where fingerprint = ?", fingerprint))
    }

    fun unknownStatusIsRejected() {
        rejectedBy("chk_ops_incident_status") { insertIncident("CLOSED") }
        assertEquals(0, count("select count(*) from ops_incident where fingerprint = ?", fingerprint))
    }

    fun oneJobPerRequestAndOneItemPerDeadLetter() {
        val incidentId = insertIncident("EXECUTING")
        val requestId = REQUEST_BASE + incidentId
        val jobId = insertJob(incidentId, requestId)
        rejectedBy("uk_ops_recovery_job_request") { insertJob(incidentId, requestId) }
        insertItem(jobId, "PENDING")
        rejectedBy("uk_ops_recovery_job_item") { insertItem(jobId, "PENDING") }
        rejectedBy("chk_ops_recovery_job_status") { insertJobWithStatus(incidentId, requestId + 1, "DONE") }
        assertEquals(1, count("select count(*) from ops_recovery_job where change_request_id = ?", requestId))
        assertEquals(1, count("select count(*) from ops_recovery_job_item where job_id = ?", jobId))
    }

    fun activeReprocessRequestIsUnique() {
        val target = "incident:$fingerprint"
        insertRequest(REPROCESS, target, "REJECTED")
        insertRequest(REPROCESS, target, "REQUESTED")
        rejectedBy(ACTIVE_INDEX) { insertRequest(REPROCESS, target, "REQUESTED") }
        rejectedBy(ACTIVE_INDEX) { insertRequest(REPROCESS, target, "APPROVED") }
        insertRequest(REPROCESS, "incident:other-$fingerprint", "REQUESTED")
        insertRequest(OTHER_TYPE, target, "REQUESTED")
        insertRequest(OTHER_TYPE, target, "REQUESTED")
        val sameTarget = "select count(*) from ops_change_request where type = ? and target = ?"
        assertEquals(2, count(sameTarget, REPROCESS, target))
        assertEquals(2, count(sameTarget, OTHER_TYPE, target))
    }

    fun cleanUp(): Int {
        val incidents = "select id from ops_incident where fingerprint = ?"
        val jobs = "select id from ops_recovery_job where incident_id in ($incidents)"
        jdbcTemplate.update("delete from ops_recovery_job_item where job_id in ($jobs)", fingerprint)
        jdbcTemplate.update("delete from ops_recovery_job where incident_id in ($incidents)", fingerprint)
        jdbcTemplate.update("delete from ops_incident where fingerprint = ?", fingerprint)
        jdbcTemplate.update("delete from ops_change_request where target in (?, ?)", *targetsOf())
        return leftovers()
    }

    private fun leftovers(): Int =
        count("select count(*) from ops_incident where fingerprint = ?", fingerprint) +
            count("select count(*) from ops_recovery_job_item where dead_letter_id = ?", UNUSED_DEAD_LETTER_ID) +
            count("select count(*) from ops_change_request where target in (?, ?)", *targetsOf())

    private fun targetsOf(): Array<Any> = arrayOf("incident:$fingerprint", "incident:other-$fingerprint")

    private fun insertRequest(
        type: String,
        target: String,
        status: String,
    ) {
        jdbcTemplate.update(
            "insert into ops_change_request " +
                "(type, target, payload, requested_by, requested_by_kind, status, created_at, updated_at) " +
                "values (?, ?, '{}', '1', 'USER', ?, ?, ?)",
            type,
            target,
            status,
            startsAt,
            startsAt,
        )
    }

    private fun insertIncident(status: String): Long {
        jdbcTemplate.update(
            "insert into ops_incident (rule_uid, fingerprint, starts_at, alert_name, status, receive_count, " +
                "last_received_at, created_at, updated_at) values (?, ?, ?, ?, ?, 1, ?, ?, ?)",
            RULE,
            fingerprint,
            startsAt,
            "경보",
            status,
            startsAt,
            startsAt,
            startsAt,
        )
        val sql = "select id from ops_incident where fingerprint = ?"
        return jdbcTemplate.queryForObject(sql, Long::class.java, fingerprint)!!
    }

    private fun insertJob(
        incidentId: Long,
        requestId: Long,
    ): Long = insertJobWithStatus(incidentId, requestId, "PENDING")

    private fun insertJobWithStatus(
        incidentId: Long,
        requestId: Long,
        status: String,
    ): Long {
        jdbcTemplate.update(
            "insert into ops_recovery_job (change_request_id, incident_id, applied_by_user_id, status, attempts, " +
                "next_attempt_at, created_at, updated_at) values (?, ?, 1, ?, 0, ?, ?, ?)",
            requestId,
            incidentId,
            status,
            startsAt,
            startsAt,
            startsAt,
        )
        val sql = "select id from ops_recovery_job where change_request_id = ?"
        return jdbcTemplate.queryForObject(sql, Long::class.java, requestId)!!
    }

    private fun insertItem(
        jobId: Long,
        status: String,
    ) {
        jdbcTemplate.update(
            "insert into ops_recovery_job_item (job_id, dead_letter_id, status, retryable, created_at, updated_at) " +
                "values (?, ?, ?, true, ?, ?)",
            jobId,
            UNUSED_DEAD_LETTER_ID,
            status,
            startsAt,
            startsAt,
        )
    }

    private fun rejectedBy(
        constraint: String,
        insert: () -> Unit,
    ) {
        val error = assertThrows(DataAccessException::class.java) { insert() }
        val message = generateSequence<Throwable>(error) { it.cause }.mapNotNull { it.message }.joinToString(" ")
        assertTrue(message.contains(constraint), message)
    }

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    companion object {
        private const val RULE = "idolglow-dead-letter-pending"
        private const val REQUEST_BASE = 900_000L
        private const val UNUSED_DEAD_LETTER_ID = 9_000_000_000L
        private const val REPROCESS = "ARCHIVE_DEAD_LETTER_REPROCESS"
        private const val OTHER_TYPE = "EVENT_MATCH_MERGE"
        private const val ACTIVE_INDEX = "uk_ops_change_request_active_reprocess"
    }
}
