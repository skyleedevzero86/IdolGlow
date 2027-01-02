package com.sleekydz86.idolglow.eventinfo.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSearchIndexPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchIndexOutcome
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventTranslationJpaRepository
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("공연 검색 색인 대조와 부분 복구 (Postgres, 가짜 색인)")
@TestPropertySource(
    properties = ["app.event-search.enabled=true", "app.event-search.repair-initial-delay-ms=3600000"],
)
class EventSearchReconcilePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var eventTranslationJpaRepository: EventTranslationJpaRepository

    @Autowired private lateinit var eventTranslationTxService: EventTranslationTxService

    @Autowired private lateinit var objectMapper: ObjectMapper

    @MockkBean private lateinit var eventSearchIndexPort: EventSearchIndexPort

    private val index = linkedMapOf<String, EventSearchDocument>()

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
        eventTranslationJpaRepository.deleteAllInBatch()
        eventMasterJpaRepository.deleteAllInBatch()
        every { eventSearchIndexPort.scan() } answers { index.values.toList() }
        every { eventSearchIndexPort.indexAll(any(), true) } answers {
            firstArg<List<EventSearchDocument>>().map(::store)
        }
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from event_outbox")
        eventTranslationJpaRepository.deleteAllInBatch()
        eventMasterJpaRepository.deleteAllInBatch()
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        fixture.cleanup()
    }

    @DisplayName("관리자 대조는 누락과 옛 버전과 번역 차이와 고아를 공통 번호로 보여 주고 색인을 고치지 않는다")
    @Test
    fun reconcileShowsDriftWithoutWriting() {
        // given
        driftedIndex()

        // when
        val (status, body) = rest(get(RECONCILE), Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(listOf(4, 1, 1, 1, 1), COUNTS.map { body.path(it).asInt() })
        assertEquals(
            listOf("missing" to "rec-missing", "version" to "rec-old", "content" to "rec-text", "orphan" to "rec-gone"),
            body.path("samples").values().map { it.path("kind").asString() to it.at("/globalIds/0").asString() },
        )
        verify(exactly = 0) { eventSearchIndexPort.indexAll(any(), any()) }
    }

    @DisplayName("부분 복구는 차이가 난 공연만 다시 넣고 고아는 삭제 표시하며 다시 대조하면 차이가 없다")
    @Test
    fun repairFixesOnlyDrift() {
        // given
        driftedIndex()

        // when
        val (status, body) = rest(post(REPAIR), Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(3 to 1, body.path("reindexed").asInt() to body.path("markedDeleted").asInt())
        assertEquals(listOf(4, 0, 0, 0, 0), COUNTS.map { body.path("after").path(it).asInt() })
        assertEquals(EventSearchDocument.DELETED, index.getValue("rec-gone").status)
        assertEquals(mapOf("en" to "Now"), index.getValue("rec-text").titles)
        assertEquals(5L, index.getValue("rec-old").metaVersion)
        assertEquals(1, auditCount())
    }

    @DisplayName("색인 버전이 DB 보다 높으면 덮지 않고 해결하지 못한 차이로 남긴다")
    @Test
    fun reportsIndexAheadOfDatabase() {
        // given
        save("rec-old", version = 5)
        index["rec-old"] = document("rec-old", version = 9)

        // when
        val (status, body) = rest(post(REPAIR), Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(0 to 1, body.path("reindexed").asInt() to body.path("unresolved").asInt())
        assertEquals(1, body.at("/after/versionMismatch").asInt())
        assertEquals(9L, index.getValue("rec-old").metaVersion)
    }

    @DisplayName("대조 도중 새로 생긴 공연을 고아로 잘못 숨기지 않는다")
    @Test
    fun keepsEventCreatedDuringCompare() {
        // given
        every { eventSearchIndexPort.scan() } answers {
            if ("rec-new" !in index) {
                save("rec-new", version = 1)
                index["rec-new"] = document("rec-new", version = 1)
            }
            index.values.toList()
        }

        // when
        val (status, body) = rest(post(REPAIR), Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(0, body.path("markedDeleted").asInt())
        assertEquals("ACTIVE", index.getValue("rec-new").status)
    }

    @DisplayName("대조와 부분 복구는 로그인이 없으면 401 일반 회원이면 403 이고 색인을 건드리지 않는다")
    @Test
    fun restAuthorization() {
        // given
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val statuses = listOf(get(RECONCILE), post(REPAIR)).map { request -> actors.map { rest(request, it).first } }

        // then
        assertEquals(listOf(listOf(401, 403), listOf(401, 403)), statuses)
        verify(exactly = 0) { eventSearchIndexPort.scan() }
        assertEquals(0, auditCount())
    }

    @DisplayName("GraphQL 대조와 부분 복구는 UNAUTHORIZED 와 FORBIDDEN 이고 관리자는 결과를 받는다")
    @Test
    fun graphqlAuthorization() {
        // given
        driftedIndex()
        val denied = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val rejected =
            listOf(GRAPHQL_RECONCILE, GRAPHQL_REPAIR).map { query ->
                denied.map { graphql(query, it).at("/errors/0/extensions/classification").asString() }
            }
        val untouched = index.getValue("rec-gone").status
        val seen = graphql(GRAPHQL_RECONCILE, Actor.ADMIN).at("/data/adminEventSearchReconcile/orphan").asInt()
        val repaired = graphql(GRAPHQL_REPAIR, Actor.ADMIN).at("/data/repairEventSearch/after/orphan").asInt()

        // then
        assertEquals(List(2) { listOf("UNAUTHORIZED", "FORBIDDEN") }, rejected)
        assertEquals(Triple("ACTIVE", 1, 0), Triple(untouched, seen, repaired))
    }

    private fun driftedIndex() {
        listOf("rec-same", "rec-missing", "rec-text").forEach { save(it, version = 1) }
        save("rec-old", version = 5)
        eventTranslationTxService.upsertProvider("rec-text", "en", "Now", null)
        jdbcTemplate.update("update event_master set meta_version = 1 where global_id = 'rec-text'")
        index["rec-same"] = document("rec-same", version = 1)
        index["rec-text"] = document("rec-text", version = 1).copy(titles = mapOf("en" to "Before"))
        index["rec-old"] = document("rec-old", version = 4)
        index["rec-gone"] = document("rec-gone", version = 2)
    }

    private fun store(document: EventSearchDocument): EventSearchIndexOutcome {
        val current = index[document.globalId]
        if (current != null && current.metaVersion > document.metaVersion) return EventSearchIndexOutcome.STALE
        index[document.globalId] = document
        return EventSearchIndexOutcome.INDEXED
    }

    private fun document(
        globalId: String,
        version: Long,
    ): EventSearchDocument =
        EventSearchDocument(globalId, "대조 공연", emptyMap(), "세종문화회관", null, null, "ACTIVE", null, version)

    private fun save(
        globalId: String,
        version: Long,
    ) {
        eventMasterJpaRepository.save(
            EventMaster(
                globalId = globalId,
                title = "대조 공연",
                normalizedTitle = "대조공연",
                startDate = null,
                endDate = null,
                venue = "세종문화회관",
                normalizedVenue = "세종문화회관",
                status = EventMasterStatus.ACTIVE,
                metaVersion = version,
            ),
        )
    }

    private fun auditCount(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from admin_audit_logs where admin_user_id = ? and action_code = 'EVENT_SEARCH_REPAIR'",
            Int::class.java,
            adminId,
        )!!

    private fun rest(
        request: MockHttpServletRequestBuilder,
        actor: Actor,
    ): Pair<Int, JsonNode> {
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val response = mockMvc.perform(request).andReturn().response
        return response.status to objectMapper.readTree(response.contentAsString.ifBlank { "{}" })
    }

    private fun graphql(
        query: String,
        actor: Actor,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun authenticationOf(actor: Actor): UsernamePasswordAuthenticationToken? =
        when (actor) {
            Actor.ANONYMOUS -> null
            Actor.ADMIN -> token("ROLE_ADMIN")
            Actor.MEMBER -> token("ROLE_USER")
        }

    private fun token(role: String): UsernamePasswordAuthenticationToken =
        UsernamePasswordAuthenticationToken("$adminId", "", listOf(SimpleGrantedAuthority(role)))

    private enum class Actor { ANONYMOUS, MEMBER, ADMIN }

    companion object {
        private const val RECONCILE = "/api/admin/event-search/reconcile"
        private const val REPAIR = "/api/admin/event-search/repair"
        private const val GRAPHQL_RECONCILE = "{ adminEventSearchReconcile { orphan samples { kind globalIds } } }"
        private const val GRAPHQL_REPAIR = "mutation { repairEventSearch { reindexed after { orphan } } }"
        private val COUNTS = listOf("expected", "missing", "versionMismatch", "contentMismatch", "orphan")
    }
}
