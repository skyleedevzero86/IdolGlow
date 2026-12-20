package com.sleekydz86.idolglow.global.infrastructure.stream

import com.sleekydz86.idolglow.eventinfo.application.EventMetaDeadLetterService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionService
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaDeadLetter
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaSnapshot
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMetaDeadLetterJpaRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("이벤트 흐름 적체 요약과 운영 지표 (Postgres)")
class StreamOpsPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var streamMetrics: StreamMetrics

    @Autowired private lateinit var meterRegistry: MeterRegistry

    @Autowired private lateinit var projectionService: EventMetaProjectionService

    @Autowired private lateinit var deadLetterService: EventMetaDeadLetterService

    @Autowired private lateinit var deadLetterRepository: EventMetaDeadLetterJpaRepository

    private lateinit var mockMvc: MockMvc

    private lateinit var seed: StreamRowSeed

    private val base = LocalDateTime.of(2026, 11, 30, 4, 0)

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        seed = StreamRowSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
        jdbcTemplate.update("delete from consumed_event")
        jdbcTemplate.update("delete from event_meta_projection")
    }

    @DisplayName("관리자 적체 요약은 보내지 않은 건과 다시 처리하지 않은 실패만 세고 오래된 순으로 보이며 이벤트 내용은 내보내지 않는다")
    @Test
    fun adminBacklogCountsOnlyPending() {
        // given
        val oldest = seed.eventOutbox(base)
        val second = seed.eventOutbox(base.plusHours(1))
        seed.eventOutbox(base.plusHours(2))
        seed.eventOutbox(base.minusDays(1), sentAt = base)
        seed.deadLetter("event_meta_dead_letter")
        seed.deadLetter("event_meta_dead_letter")
        seed.deadLetter("event_meta_dead_letter", reprocessedAt = base)
        seed.archiveOutbox(base.plusDays(8), targetId = 41)
        seed.archiveOutbox(base, targetId = 42, sentAt = base)

        // when
        val event = rest(EVENT_PATH, ADMIN)
        val archive = rest(ARCHIVE_PATH, ADMIN)

        // then
        assertEquals(200, event.first)
        assertEquals("event", event.second.path("stream").asString())
        assertFalse(event.second.path("enabled").asBoolean())
        assertEquals(3, event.second.path("unsent").asInt())
        assertEquals(2, event.second.path("pendingDeadLetters").asInt())
        assertEquals("2026-11-30T04:00:00", event.second.path("oldestUnsentAt").asString())
        val firstTwo = event.second.path("oldestUnsent").values().take(2).map { it.path("eventId").asString() }
        assertEquals(listOf(oldest, second), firstTwo)
        assertEquals(1, archive.second.path("unsent").asInt())
        assertEquals("41", archive.second.at("/oldestUnsent/0/target").asString())
        assertEquals("SCHOOL:UPDATED", archive.second.at("/oldestUnsent/0/type").asString())
        assertFalse(event.third.contains("payload-must-not-leak") || archive.third.contains("payload-must-not-leak"))
    }

    @DisplayName("적체 요약은 로그인이 없으면 401 일반 회원이면 403 이고 GraphQL 은 UNAUTHORIZED 와 FORBIDDEN 이다")
    @Test
    fun backlogIsAdminOnly() {
        // given
        seed.eventOutbox(base)

        // when
        val rest = listOf(EVENT_PATH, ARCHIVE_PATH).map { listOf(rest(it, null).first, rest(it, MEMBER).first) }
        val graphql =
            listOf(EVENT_QUERY, ARCHIVE_QUERY).map { query ->
                listOf(null, MEMBER).map { graphql(query, it).at("/errors/0/extensions/classification").asString() }
            }
        val admin = graphql(EVENT_QUERY, ADMIN).at("/data/adminEventMetaStreamBacklog")

        // then
        assertEquals(listOf(listOf(401, 403), listOf(401, 403)), rest)
        assertEquals(listOf(listOf("UNAUTHORIZED", "FORBIDDEN"), listOf("UNAUTHORIZED", "FORBIDDEN")), graphql)
        assertEquals(1, admin.path("unsent").asInt())
        assertEquals("UPDATED", admin.at("/oldestUnsent/0/type").asString())
    }

    @DisplayName("지표 갱신은 실제 DB 의 미전송 수와 미처리 실패 수를 읽는다")
    @Test
    fun metricsReadDatabase() {
        // given
        seed.eventOutbox(LocalDateTime.now().minusMinutes(10))
        seed.eventOutbox(LocalDateTime.now())
        seed.archiveOutbox(LocalDateTime.now(), targetId = 7)
        seed.deadLetter("archive_dead_letter")

        // when
        streamMetrics.refresh()

        // then
        assertEquals(2.0, gauge(StreamMetrics.UNSENT, "event"))
        assertEquals(1.0, gauge(StreamMetrics.UNSENT, "archive"))
        assertEquals(1.0, gauge(StreamMetrics.DEAD_LETTER_PENDING, "archive"))
        assertEquals(0.0, gauge(StreamMetrics.DEAD_LETTER_PENDING, "event"))
        assertEquals(true, gauge(StreamMetrics.OLDEST_UNSENT_SECONDS, "event") >= TEN_MINUTES)
    }

    @DisplayName("같은 이벤트를 두 번 받으면 첫 처리 1 중복 1 로 세고 다시 처리는 성공과 실패를 따로 센다")
    @Test
    fun consumeAndReprocessCounters() {
        // given
        val firstBefore = consumed("first")
        val duplicateBefore = consumed("duplicate")
        val successBefore = reprocessed("success")
        val failureBefore = reprocessed("failure")
        val message = message(withSnapshot = true)
        val good = saveDeadLetter(message(withSnapshot = true))
        val bad = saveDeadLetter(message(withSnapshot = false))

        // when
        projectionService.apply(message)
        projectionService.apply(message)
        val first = consumed("first") - firstBefore
        val duplicate = consumed("duplicate") - duplicateBefore
        deadLetterService.reprocess(good.id)
        assertThrows<CustomException> { deadLetterService.reprocess(bad.id) }

        // then
        assertEquals(1.0, first)
        assertEquals(1.0, duplicate)
        assertEquals(1.0, reprocessed("success") - successBefore)
        assertEquals(1.0, reprocessed("failure") - failureBefore)
    }

    @DisplayName("소비 처리가 실패해 되돌려지면 첫 처리로 세지 않는다")
    @Test
    fun rolledBackConsumeIsNotCounted() {
        // given
        val firstBefore = consumed("first")
        val broken = message(withSnapshot = false)

        // when
        assertThrows<IllegalArgumentException> { projectionService.apply(broken) }

        // then
        assertEquals(0.0, consumed("first") - firstBefore)
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from consumed_event", Int::class.java))
    }

    private fun consumed(result: String): Double =
        meterRegistry
            .find(StreamMetrics.CONSUME)
            .tag("consumer", EventMetaProjectionService.CONSUMER)
            .tag("result", result)
            .counter()
            ?.count() ?: 0.0

    private fun reprocessed(result: String): Double =
        meterRegistry
            .find(StreamMetrics.REPROCESS)
            .tag("stream", "event")
            .tag("result", result)
            .counter()
            ?.count() ?: 0.0

    private fun gauge(
        name: String,
        stream: String,
    ): Double =
        meterRegistry
            .get(name)
            .tag("stream", stream)
            .gauge()
            .value()

    private fun message(withSnapshot: Boolean): EventMetaMessage =
        EventMetaMessage(
            eventId = UUID.randomUUID().toString(),
            eventType = "UPDATED",
            globalId = UUID.randomUUID().toString(),
            metaVersion = 1,
            occurredAt = "2026-12-20T09:00:00+09:00",
            changedFields = listOf("venue"),
            snapshot =
                if (withSnapshot) {
                    EventMetaSnapshot(
                        title = "공연",
                        startDate = LocalDate.of(2026, 12, 1),
                        endDate = LocalDate.of(2026, 12, 3),
                        venue = "세종문화회관",
                        status = "ACTIVE",
                    )
                } else {
                    null
                },
        )

    private fun saveDeadLetter(message: EventMetaMessage): EventMetaDeadLetter =
        deadLetterRepository.save(
            EventMetaDeadLetter(
                consumerName = EventMetaProjectionService.CONSUMER,
                eventId = message.eventId,
                payload = objectMapper.writeValueAsString(message),
                errorType = "java.lang.IllegalStateException",
                failedAt = LocalDateTime.now(),
            ),
        )

    private fun rest(
        path: String,
        role: String?,
    ): Triple<Int, JsonNode, String> {
        val request = get(path)
        role?.let { request.with(authentication(token(it))) }
        val response = mockMvc.perform(request).andReturn().response
        val body = response.contentAsString
        val json = if (body.isBlank()) objectMapper.createObjectNode() else objectMapper.readTree(body)
        return Triple(response.status, json, body)
    }

    private fun graphql(
        query: String,
        role: String?,
    ): JsonNode {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        role?.let { request.with(authentication(token(it))) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun token(role: String): UsernamePasswordAuthenticationToken =
        UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority(role)))

    companion object {
        private const val EVENT_PATH: String = "/api/admin/event-meta/dead-letters/backlog"
        private const val ARCHIVE_PATH: String = "/admin/archive/dead-letters/backlog"
        private const val ADMIN: String = "ROLE_ADMIN"
        private const val MEMBER: String = "ROLE_USER"
        private const val TEN_MINUTES: Double = 600.0
        private const val FIELDS: String =
            "{ stream enabled unsent oldestUnsentAt pendingDeadLetters " +
                "oldestUnsent { id eventId type target createdAt } }"
        private const val EVENT_QUERY: String = "query { adminEventMetaStreamBacklog $FIELDS }"
        private const val ARCHIVE_QUERY: String = "query { adminArchiveStreamBacklog $FIELDS }"
    }
}
