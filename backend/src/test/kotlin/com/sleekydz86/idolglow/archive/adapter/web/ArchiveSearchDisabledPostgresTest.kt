package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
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
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.context.TestSecurityContextHolder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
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

@DisplayName("검색 설정이 꺼진 아카이브 검색 (Postgres)")
class ArchiveSearchDisabledPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
        clean()
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        TestSecurityContextHolder.clearContext()
        clean()
        fixture.cleanup()
    }

    @DisplayName("S3 설정이 꺼져 있으면 방문자 검색과 관리자 검색과 다시 만들기가 503 ARCHIVE_SEARCH_DISABLED 이다")
    @Test
    fun restAnswersDisabled() {
        // given
        val visitor = get("/api/idolglow/archive/search").param("q", "강좌")
        val admin = get("/admin/archive/search").param("q", "강좌")
        val reindex = post("/admin/archive/search/reindex")

        // when
        val answers = listOf(rest(visitor, Actor.ANONYMOUS), rest(admin, Actor.ADMIN), rest(reindex, Actor.ADMIN))

        // then
        assertEquals(listOf(DISABLED_STATUS, DISABLED_STATUS, DISABLED_STATUS), answers.map { it.first })
        assertEquals(listOf(DISABLED, DISABLED, DISABLED), answers.map { it.second.path("errorCode").asString() })
        assertEquals(0, auditCount())
    }

    @DisplayName("S3 설정이 꺼져 있으면 GraphQL 검색과 다시 만들기도 ARCHIVE_SEARCH_DISABLED 이다")
    @Test
    fun graphqlAnswersDisabled() {
        // given
        val operations =
            listOf(
                "query { archiveSearch(q: \"강좌\") { query } }" to Actor.ANONYMOUS,
                "query { adminArchiveSearch(q: \"강좌\") { query } }" to Actor.ADMIN,
                "mutation { reindexArchiveSearch { indexed } }" to Actor.ADMIN,
            )

        // when
        val answers = operations.map { (query, actor) -> graphql(query, actor).at("/errors/0/extensions") }

        // then
        assertEquals(listOf(DISABLED, DISABLED, DISABLED), answers.map { it.path("errorCode").asString() })
        assertEquals(List(operations.size) { DISABLED_STATUS }, answers.map { it.path("status").asInt() })
    }

    @DisplayName("S3 설정이 꺼져 있어도 학교 등록은 성공한다")
    @Test
    fun schoolRegistrationStillWorks() {
        // given
        val input = ArchiveSchoolFixtures.input()

        SecurityContextHolder.getContext().authentication = token("ROLE_ADMIN")

        // when
        val created = archiveSchoolAdminService.createSchool(input)

        // then
        assertEquals(input.name, jdbcTemplate.queryForObject(SCHOOL_NAME, String::class.java, created.id))
    }

    private fun auditCount(): Int = jdbcTemplate.queryForObject(AUDIT_COUNT, Int::class.java, adminId)!!

    private fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
    }

    private fun rest(
        request: MockHttpServletRequestBuilder,
        actor: Actor,
    ): Pair<Int, JsonNode> {
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val response = mockMvc.perform(request).andReturn().response
        val body = response.contentAsString.ifBlank { "{}" }
        return response.status to objectMapper.readTree(body)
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
        private const val DISABLED = "ARCHIVE_SEARCH_DISABLED"
        private const val DISABLED_STATUS = 503
        private const val SCHOOL_NAME = "select name from archive_schools where id = ?"
        private const val AUDIT_COUNT =
            "select count(*) from admin_audit_logs where admin_user_id = ? and action_code = 'ARCHIVE_SEARCH_REINDEX'"
    }
}
