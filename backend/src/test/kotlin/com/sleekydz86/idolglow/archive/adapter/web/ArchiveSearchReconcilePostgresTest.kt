package com.sleekydz86.idolglow.archive.adapter.web

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveGuidePlaceJpaRepository
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveSearchTranslationJdbcAdapter
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveSearchTranslationSeed
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.time.LocalDate
import java.util.UUID

@DisplayName("아카이브 검색 색인 대조·부분 복구와 공개 번역 읽기 (Postgres, 가짜 색인)")
@TestPropertySource(
    properties = ["app.archive.search.enabled=true", "app.archive.search.repair-initial-delay-ms=3600000"],
)
class ArchiveSearchReconcilePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var placeRepository: ArchiveGuidePlaceJpaRepository

    @Autowired private lateinit var translationAdapter: ArchiveSearchTranslationJdbcAdapter

    @Autowired private lateinit var objectMapper: ObjectMapper

    @MockkBean private lateinit var archiveSearchIndexPort: ArchiveSearchIndexPort

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var seed: ArchiveSearchTranslationSeed

    private lateinit var place: ArchiveGuidePlace

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
        seed = ArchiveSearchTranslationSeed(jdbcTemplate)
        place = savePlace()
        seed.translation("GUIDE_PLACE", "${place.id}", "ja", "VISIBLE", """{"name":"聖水 韓牛グリル"}""")
    }

    @AfterEach
    fun tearDown() {
        seed.clean()
        placeRepository.deleteById(place.id)
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        fixture.cleanup()
    }

    @DisplayName("공개 번역만 언어별로 읽고 검수 대기·건너뜀·실패·한국어·모르는 언어·빈 내용은 뺀다")
    @Test
    fun readsOnlyVisibleTranslations() {
        // given
        val article = fixture.article(LocalDate.now(), "${fixture.token} 성수 글")
        val english = """{"title":"Seongsu story","kicker":"k","summary":"Hanwoo"}"""
        seed.translation("ARTICLE", article.key, "en", "VISIBLE", english)
        seed.translation("ARTICLE", article.key, "zh", "VISIBLE", """{"title":"  ","summary":""}""")
        seed.translation("ARTICLE", article.key, "ja", "REVIEW", """{"title":"聖水の記事"}""")
        val key = "${place.id}"
        seed.translation("GUIDE_PLACE", key, "en", "SKIPPED", """{"name":"Seongsu Grill"}""")
        seed.translation("GUIDE_PLACE", key, "zh", "FAILED", """{"name":"圣水"}""")
        seed.translation("GUIDE_PLACE", key, "ko", "VISIBLE", """{"name":"성수"}""")
        seed.translation("GUIDE_PLACE", key, "fr", "VISIBLE", """{"name":"Seongsu"}""")

        // when
        val articles = translationAdapter.visibleFor(ArchiveTargetType.ARTICLE, listOf(article.id))
        val places = translationAdapter.visibleFor(ArchiveTargetType.GUIDE_PLACE, listOf(place.id))
        val schools = translationAdapter.visibleFor(ArchiveTargetType.SCHOOL, listOf(place.id))

        // then
        assertEquals(mapOf(article.id to mapOf("en" to ArchiveSearchTranslation("Seongsu story", "Hanwoo"))), articles)
        assertEquals(mapOf(place.id to mapOf("ja" to ArchiveSearchTranslation("聖水 韓牛グリル", null))), places)
        assertEquals(emptyMap<Long, Any>(), schools)
    }

    @DisplayName("관리자 대조는 번역이 달라진 장소와 고아 문서를 대상 ID 로 보여 주고 색인을 고치지 않는다")
    @Test
    fun adminReconcileShowsDrift() {
        // given
        every { archiveSearchIndexPort.scan() } returns listOf(staleEntry(), ORPHAN)

        // when
        val (status, body) = rest(get(RECONCILE), Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(1, body.path("orphan").asInt())
        assertTrue("GUIDE_PLACE-${place.id}" in body.at("/samples/translation").values().map { it.asString() })
        assertEquals(listOf("GUIDE_PLACE-$ORPHAN_ID"), body.at("/samples/orphan").values().map { it.asString() })
        verify(exactly = 0) { archiveSearchIndexPort.index(any(), any()) }
    }

    @DisplayName("관리자 부분 복구는 장소를 공개 번역과 함께 다시 색인하고 고아는 삭제 표시하며 감사 기록을 남긴다")
    @Test
    fun adminRepairReindexesWithTranslations() {
        // given
        every { archiveSearchIndexPort.scan() } returns listOf(staleEntry(), ORPHAN)
        val stored = mutableListOf<ArchiveSearchDocument>()
        every { archiveSearchIndexPort.index(capture(stored), true) } returns ArchiveSearchIndexOutcome.INDEXED

        // when
        val (status, body) = rest(post(REPAIR), Actor.ADMIN)

        // then
        val mine = stored.single { it.targetType == ArchiveTargetType.GUIDE_PLACE && it.targetId == place.id }
        val tombstone = stored.single { it.targetId == ORPHAN_ID }
        assertEquals(200, status)
        assertEquals(mapOf("ja" to ArchiveSearchTranslation("聖水 韓牛グリル", null)), mine.translations)
        assertEquals(true to ORPHAN.version, tombstone.deleted to tombstone.version)
        assertEquals(1, body.path("markedDeleted").asInt())
        assertEquals(1, auditCount())
    }

    @DisplayName("대조와 부분 복구는 로그인이 없으면 401 일반 회원이면 403 이고 색인을 건드리지 않는다")
    @Test
    fun restAuthorization() {
        // given
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val reconcile = actors.map { rest(get(RECONCILE), it).first }
        val repair = actors.map { rest(post(REPAIR), it).first }

        // then
        assertEquals(listOf(401, 403), reconcile)
        assertEquals(listOf(401, 403), repair)
        verify(exactly = 0) { archiveSearchIndexPort.scan() }
        verify(exactly = 0) { archiveSearchIndexPort.index(any(), any()) }
        assertEquals(0, auditCount())
    }

    @DisplayName("GraphQL 대조와 부분 복구는 UNAUTHORIZED 와 FORBIDDEN 이고 관리자는 유형별 예시를 받는다")
    @Test
    fun graphqlAuthorization() {
        // given
        every { archiveSearchIndexPort.scan() } returns listOf(staleEntry(), ORPHAN)
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val query = actors.map { graphql(GRAPHQL_RECONCILE, it).at("/errors/0/extensions/classification").asString() }
        val mutation = actors.map { graphql(GRAPHQL_REPAIR, it).at("/errors/0/extensions/classification").asString() }
        val admin = graphql(GRAPHQL_RECONCILE, Actor.ADMIN).at("/data/adminArchiveSearchReconcile")

        // then
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), query)
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), mutation)
        assertEquals(1, admin.path("orphan").asInt())
        val kinds = admin.path("samples").values().map { it.path("kind").asString() }
        assertEquals(listOf("missing", "version", "translation", "orphan"), kinds)
        verify(exactly = 0) { archiveSearchIndexPort.index(any(), any()) }
    }

    private fun staleEntry(): ArchiveIndexedEntry =
        ArchiveIndexedEntry(ArchiveTargetType.GUIDE_PLACE, place.id, place.version, false, "")

    private fun auditCount(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from admin_audit_logs where admin_user_id = ? and action_code = 'ARCHIVE_SEARCH_REPAIR'",
            Int::class.java,
            adminId,
        )!!

    private fun savePlace(): ArchiveGuidePlace {
        val draft =
            ArchiveGuidePlaceInput(
                kind = "FOOD",
                code = "reconcile${UUID.randomUUID().toString().take(8)}",
                parentCode = null,
                category = "grill",
                name = "성수 한우 구이",
                price = 1000L,
                latitude = null,
                longitude = null,
                imageUrls = emptyList(),
                tags = emptyList(),
                displayOrder = 1,
            ).toDraft()
        return placeRepository.saveAndFlush(ArchiveGuidePlace.create(draft, ArchiveContentStatus.PUBLISHED))
    }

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
        private const val RECONCILE = "/admin/archive/search/reconcile"
        private const val REPAIR = "/admin/archive/search/repair"
        private const val ORPHAN_ID = 987_654_321L
        private val ORPHAN = ArchiveIndexedEntry(ArchiveTargetType.GUIDE_PLACE, ORPHAN_ID, 7, false, "")
        private const val GRAPHQL_RECONCILE =
            "{ adminArchiveSearchReconcile { orphan translationMismatch samples { kind documentIds } } }"
        private const val GRAPHQL_REPAIR = "mutation { repairArchiveSearch { reindexed markedDeleted unresolved } }"
    }
}
