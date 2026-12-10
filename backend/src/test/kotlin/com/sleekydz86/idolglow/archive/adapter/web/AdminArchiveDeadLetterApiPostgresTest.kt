package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

@DisplayName("관리자 아카이브 실패 목록 API")
class AdminArchiveDeadLetterApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private val asAdmin = user("1").roles("ADMIN")

    private val asMember = user("2").roles("USER")

    private val targetId = TARGET_BASE + Random.nextLong(TARGET_RANGE)

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from admin_audit_logs where action_code = ?", AUDIT_ACTION)
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from consumed_event where consumer_name = ?", ArchiveMetaProjectionService.CONSUMER)
    }

    @DisplayName("실패 목록과 다시 처리는 관리자만 할 수 있고 거절된 요청은 아무것도 바꾸지 않는다")
    @Test
    fun deadLettersAreAdminOnly() {
        // given
        val id = failed(payload(change()))

        // when
        val anonymousList = mockMvc.perform(get(PATH))
        val memberList = mockMvc.perform(get(PATH).with(asMember))
        val anonymousReprocess = mockMvc.perform(post("$PATH/$id/reprocess"))
        val memberReprocess = mockMvc.perform(post("$PATH/$id/reprocess").with(asMember))

        // then
        anonymousList.andExpect(status().isUnauthorized)
        memberList.andExpect(status().isForbidden)
        anonymousReprocess.andExpect(status().isUnauthorized)
        memberReprocess.andExpect(status().isForbidden)
        assertNull(reprocessedAt(id))
        assertEquals(0, projectionCount())
    }

    @DisplayName("목록은 아직 다시 처리하지 않은 건만 보이고 pendingOnly=false 면 전부 보인다")
    @Test
    fun listShowsPendingByDefault() {
        // given
        val pending = failed(payload(change()))
        val done = failed(payload(change()))
        mockMvc.perform(post("$PATH/$done/reprocess").with(asAdmin)).andExpect(status().isOk)

        // when
        val pendingOnly = mockMvc.perform(get(PATH).with(asAdmin))
        val all = mockMvc.perform(get(PATH).param("pendingOnly", "false").with(asAdmin))

        // then
        pendingOnly
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(pending))
            .andExpect(jsonPath("$[0].consumerName").value(ArchiveMetaProjectionService.CONSUMER))
            .andExpect(jsonPath("$[0].errorType").value(ERROR_TYPE))
        all.andExpect(status().isOk).andExpect(jsonPath("$.length()").value(2))
    }

    @DisplayName("P6 다시 처리에 성공하면 조회용 메타에 반영되고 또 요청하면 409 ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED 다")
    @Test
    fun reprocessOnce() {
        // given
        val id = failed(payload(change(title = "다시 처리한 글 😀")))

        // when
        val first = mockMvc.perform(post("$PATH/$id/reprocess").with(asAdmin))
        val reprocessedAtAfterFirst = reprocessedAt(id)
        val second = mockMvc.perform(post("$PATH/$id/reprocess").with(asAdmin))

        // then
        first
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.result").value("APPLIED"))
            .andExpect(jsonPath("$.deadLetter.id").value(id))
        second
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED"))
        assertNotNull(reprocessedAtAfterFirst)
        assertEquals(reprocessedAtAfterFirst, reprocessedAt(id))
        assertEquals(
            "다시 처리한 글 😀",
            jdbcTemplate.queryForObject("select title from archive_meta_projection", String::class.java),
        )
        assertEquals(1, projectionCount())
    }

    @DisplayName("L2 같은 실패 건을 같은 순간에 두 번 다시 처리하면 하나만 200 이고 다른 하나는 409 ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED 다")
    @Test
    fun concurrentReprocessSucceedsOnce() {
        // given
        val ids = (1..CONCURRENT_ROUNDS).map { failed(payload(change().copy(targetId = targetId + it))) }
        val pool = Executors.newFixedThreadPool(2)

        // when
        val outcomes =
            ids.map { id ->
                val barrier = CyclicBarrier(2)
                val calls =
                    List(2) {
                        pool.submit(
                            Callable {
                                barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                                val response =
                                    mockMvc.perform(post("$PATH/$id/reprocess").with(asAdmin)).andReturn().response
                                response.status to response.contentAsString
                            },
                        )
                    }
                calls.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.sortedBy { it.first }
            }
        pool.shutdown()

        // then
        assertEquals(List(CONCURRENT_ROUNDS) { listOf(200, 409) }, outcomes.map { pair -> pair.map { it.first } })
        assertEquals(
            List(CONCURRENT_ROUNDS) { true },
            outcomes.map { it.last().second.contains("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED") },
        )
        assertEquals(CONCURRENT_ROUNDS, projectionCount())
        assertEquals(CONCURRENT_ROUNDS, auditCount())
    }

    @DisplayName("L3 다시 처리에 성공하면 감사 기록이 한 줄 남고 실패하면 남지 않는다")
    @Test
    fun reprocessLeavesAuditOnlyOnSuccess() {
        // given
        val good = failed(payload(change()))
        val bad = failed(payload(change().copy(targetType = "COURSE")))

        // when
        mockMvc.perform(post("$PATH/$good/reprocess").with(asAdmin)).andExpect(status().isOk)
        mockMvc.perform(post("$PATH/$bad/reprocess").with(asAdmin)).andExpect(status().isConflict)
        mockMvc.perform(post("$PATH/$good/reprocess").with(asAdmin)).andExpect(status().isConflict)

        // then
        val audits =
            jdbcTemplate.queryForList(
                "select admin_user_id, target_type, target_id, detail from admin_audit_logs where action_code = ?",
                AUDIT_ACTION,
            )
        assertEquals(1, audits.size)
        assertEquals(1L, (audits.single()["admin_user_id"] as Number).toLong())
        assertEquals("ARCHIVE_DEAD_LETTER", audits.single()["target_type"])
        assertEquals(good, (audits.single()["target_id"] as Number).toLong())
        assertEquals("result=APPLIED", audits.single()["detail"])
    }

    @DisplayName("P7 다시 처리가 또 실패하면 409 ARCHIVE_DEAD_LETTER_REPROCESS_FAILED 이고 다시 처리 안 됨으로 남는다")
    @Test
    fun failedReprocessStaysPending() {
        // given
        val unknownTarget = failed(payload(change().copy(targetType = "COURSE")))
        val unreadable = failed("{깨진 내용", fallbackEventId = "unreadable-0-7")

        // when
        val unknownTargetResult = mockMvc.perform(post("$PATH/$unknownTarget/reprocess").with(asAdmin))
        val unreadableResult = mockMvc.perform(post("$PATH/$unreadable/reprocess").with(asAdmin))

        // then
        unknownTargetResult
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_DEAD_LETTER_REPROCESS_FAILED"))
        unreadableResult
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_DEAD_LETTER_REPROCESS_FAILED"))
        assertNull(reprocessedAt(unknownTarget))
        assertNull(reprocessedAt(unreadable))
        assertEquals(0, projectionCount())
        assertEquals(
            "unreadable-0-7",
            jdbcTemplate.queryForObject(
                "select event_id from archive_dead_letter where id = ?",
                String::class.java,
                unreadable,
            ),
        )
    }

    @DisplayName("없는 실패 건은 404 이고 처리기를 모르는 건은 409 ARCHIVE_DEAD_LETTER_UNKNOWN_CONSUMER 다")
    @Test
    fun unknownDeadLetterAndConsumer() {
        // given
        val unknownConsumer = failed(payload(change()), consumerName = "unknown")

        // when
        val missing = mockMvc.perform(post("$PATH/999999999/reprocess").with(asAdmin))
        val noHandler = mockMvc.perform(post("$PATH/$unknownConsumer/reprocess").with(asAdmin))

        // then
        missing
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_DEAD_LETTER_NOT_FOUND"))
        noHandler
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_DEAD_LETTER_UNKNOWN_CONSUMER"))
        assertNull(reprocessedAt(unknownConsumer))
        assertEquals(0, projectionCount())
    }

    @DisplayName("같은 처리기의 같은 변경은 실패 목록에 한 줄만 남는다")
    @Test
    fun sameFailureIsRecordedOnce() {
        // given
        val payload = payload(change())

        // when
        failed(payload)
        val recordedAgain = archiveDeadLetterService.record(failure(payload))

        // then
        assertEquals(false, recordedAgain)
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from archive_dead_letter", Int::class.java))
    }

    private fun failure(
        payload: String,
        consumerName: String = ArchiveMetaProjectionService.CONSUMER,
        fallbackEventId: String = "unreadable-0-0",
    ): FailedArchiveChange = FailedArchiveChange(consumerName, payload, ERROR_TYPE, fallbackEventId)

    private fun failed(
        payload: String,
        consumerName: String = ArchiveMetaProjectionService.CONSUMER,
        fallbackEventId: String = "unreadable-0-0",
    ): Long {
        archiveDeadLetterService.record(failure(payload, consumerName, fallbackEventId))
        return jdbcTemplate.queryForObject("select max(id) from archive_dead_letter", Long::class.java)!!
    }

    private fun reprocessedAt(id: Long): Timestamp? =
        jdbcTemplate.queryForObject(
            "select reprocessed_at from archive_dead_letter where id = ?",
            Timestamp::class.java,
            id,
        )

    private fun auditCount(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from admin_audit_logs where action_code = ?",
            Int::class.java,
            AUDIT_ACTION,
        )!!

    private fun projectionCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_meta_projection", Int::class.java)!!

    private fun payload(message: ArchiveChangeMessage): String = objectMapper.writeValueAsString(message)

    private fun change(title: String = "실패했던 글"): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = UUID.randomUUID().toString(),
            changeType = "CREATED",
            targetType = "ARTICLE",
            targetId = targetId,
            version = 1,
            occurredAt = "2026-12-08T10:00:00+09:00",
            snapshot = ArchiveChangeSnapshot(title, "요약", listOf("여행"), "news", null, false),
        )

    companion object {
        private const val PATH = "/admin/archive/dead-letters"
        private const val ERROR_TYPE = "org.springframework.dao.CannotAcquireLockException"
        private const val AUDIT_ACTION = "ARCHIVE_DEAD_LETTER_REPROCESS"
        private const val CONCURRENT_ROUNDS = 10
        private const val WAIT_SECONDS = 20L
        private const val TARGET_BASE = 6_000_000L
        private const val TARGET_RANGE = 1_000_000L
    }
}
