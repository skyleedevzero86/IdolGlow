package com.sleekydz86.idolglow.translation.application

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.domain.TranslationGlossaryTerm
import com.sleekydz86.idolglow.translation.infrastructure.TranslationGlossaryTermJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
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
import java.util.UUID

@DisplayName("번역 관리 용어집 목록의 서버 쪽 페이지·검색·필터·정렬과 권한 (Postgres)")
class TranslationAdminPagingPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var repository: TranslationGlossaryTermJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private val token = UUID.randomUUID().toString().take(8)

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
    fun tearDown() {
        clean()
    }

    private fun clean() {
        jdbcTemplate.update("delete from translation_glossary_term where source_term like ?", "%$token%")
    }

    private fun seed() {
        listOf("성수", "잠실", "강남", "서울역", "홍대").forEach { repository.save(TranslationGlossaryTerm.keep("$token $it")) }
        repository.save(TranslationGlossaryTerm.fixed("$token 한우", "en", "Hanwoo"))
        repository.save(TranslationGlossaryTerm.fixed("$token 한우", "ja", "韓牛"))
        repository.save(TranslationGlossaryTerm.fixed("$token 100%_할인", "en", "100% off"))
    }

    private fun page(vararg params: Pair<String, String>): Pair<Int, JsonNode> {
        val request = get(GLOSSARY_PATH)
        params.forEach { (name, value) -> request.param(name, value) }
        return call(request, true)
    }

    private fun call(
        request: MockHttpServletRequestBuilder,
        admin: Boolean?,
    ): Pair<Int, JsonNode> {
        when (admin) {
            true -> request.with(authentication(auth("ROLE_ADMIN")))
            false -> request.with(authentication(auth("ROLE_USER")))
            null -> Unit
        }
        val response = mockMvc.perform(request).andReturn().response
        return response.status to objectMapper.readTree(response.contentAsString.ifBlank { "{}" })
    }

    private fun auth(role: String) = UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority(role)))

    private fun graphql(
        query: String,
        admin: Boolean?,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        when (admin) {
            true -> request.with(authentication(auth("ROLE_ADMIN")))
            false -> request.with(authentication(auth("ROLE_USER")))
            null -> Unit
        }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun statusOf(
        request: MockHttpServletRequestBuilder,
        admin: Boolean?,
    ): Int = call(request, admin).first

    private fun errorOf(body: JsonNode): String = body.at("/errors/0/extensions/classification").asString()

    private fun JsonNode.terms(): List<String> = path("items").values().map { it.path("sourceTerm").asString() }

    @DisplayName("용어집은 페이지 크기로 잘려 나오고 전체 건수와 마지막 페이지 여부를 함께 준다")
    @Test
    fun glossaryIsPagedOnTheServer() {
        // given
        seed()

        // when
        val first = page("q" to token, "size" to "3", "page" to "0", "sort" to "term").second
        val last = page("q" to token, "size" to "3", "page" to "2", "sort" to "term").second
        val beyond = page("q" to token, "size" to "3", "page" to "9", "sort" to "term").second

        // then
        assertEquals(3, first.path("items").size())
        assertEquals(8, first.path("totalElements").asInt())
        assertEquals(3, first.path("totalPages").asInt())
        assertEquals(true, first.path("hasNext").asBoolean())
        assertEquals(2, last.path("items").size())
        assertEquals(false, last.path("hasNext").asBoolean())
        assertEquals(0, beyond.path("items").size())
    }

    @DisplayName("검색어는 원어와 번역어에서 대소문자 구분 없이 찾고 퍼센트와 밑줄은 글자 그대로 취급한다")
    @Test
    fun keywordSearchTreatsWildcardsAsLiteral() {
        // given
        seed()

        // when
        val byTarget = page("q" to "hanwoo", "size" to "50").second.terms()
        val literal = page("q" to "100%_", "size" to "50").second.terms()
        val wildcard = page("q" to "%", "size" to "50").second.terms()
        val hangul = page("q" to "$token 잠실", "size" to "50").second.terms()
        val japanese = page("q" to "韓牛", "size" to "50").second.terms()

        // then
        assertEquals(listOf("$token 한우"), byTarget)
        assertEquals(listOf("$token 100%_할인"), literal)
        assertEquals(listOf("$token 100%_할인"), wildcard)
        assertEquals(listOf("$token 잠실"), hangul)
        assertEquals(listOf("$token 한우"), japanese)
    }

    @DisplayName("언어 필터와 방식 필터는 각각 따로 걸러내고 정렬은 지정한 기준을 따른다")
    @Test
    fun localeModeAndSortAreApplied() {
        // given
        seed()

        // when
        val ja = page("q" to token, "locale" to "ja", "size" to "50").second.terms()
        val keep = page("q" to token, "mode" to "keep", "size" to "50").second
        val fixed = page("q" to token, "mode" to "FIXED", "size" to "50").second
        val ascending = page("q" to token, "mode" to "KEEP", "sort" to "term", "size" to "50").second.terms()
        val oldest = page("q" to token, "mode" to "KEEP", "sort" to "oldest", "size" to "50").second.terms()
        val newest = page("q" to token, "mode" to "KEEP", "sort" to "newest", "size" to "50").second.terms()

        // then
        assertEquals(listOf("$token 한우"), ja)
        assertEquals(5, keep.path("totalElements").asInt())
        assertEquals(3, fixed.path("totalElements").asInt())
        assertEquals(ascending.sorted(), ascending)
        assertEquals(oldest.reversed(), newest)
        assertEquals("$token 성수", oldest.first())
    }

    @DisplayName("크기가 100을 넘으면 100으로 맞추고 알 수 없는 정렬 값은 최신순으로 본다")
    @Test
    fun sizeIsCappedAndUnknownSortFallsBack() {
        // given
        seed()

        // when
        val capped = page("q" to token, "size" to "100000").second
        val unknown = page("q" to token, "mode" to "KEEP", "sort" to "nonsense", "size" to "50").second.terms()
        val newest = page("q" to token, "mode" to "KEEP", "sort" to "newest", "size" to "50").second.terms()

        // then
        assertEquals(100, capped.path("size").asInt())
        assertEquals(newest, unknown)
    }

    @DisplayName("관리자가 아니면 REST 목록은 401 과 403 이고 GraphQL 은 UNAUTHORIZED 와 FORBIDDEN 이다")
    @Test
    fun onlyAdminCanReadPages() {
        // given
        seed()
        val glossary = "{ adminTranslationGlossaryPage(q: \"$token\", size: 2) { totalElements items { sourceTerm } } }"
        val summary = "{ adminTranslationSummaryPage(size: 2) { totalElements } }"

        // when
        val restStatuses =
            listOf(null, false, true).map { statusOf(get(GLOSSARY_PATH).param("q", token), it) } +
                listOf(null, false, true).map { statusOf(get("/api/admin/translations/summary/page"), it) }
        val glossaryErrors = listOf(null, false).map { errorOf(graphql(glossary, it)) }
        val summaryErrors = listOf(null, false).map { errorOf(graphql(summary, it)) }
        val asAdmin = graphql(glossary, true)
        val summaryAsAdmin = graphql(summary, true)

        // then
        assertEquals(listOf(401, 403, 200, 401, 403, 200), restStatuses)
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), glossaryErrors)
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), summaryErrors)
        assertEquals(8, asAdmin.at("/data/adminTranslationGlossaryPage/totalElements").asInt())
        assertEquals(2, asAdmin.at("/data/adminTranslationGlossaryPage/items").size())
        assertEquals(true, summaryAsAdmin.at("/data/adminTranslationSummaryPage/totalElements").isNumber)
    }

    companion object {
        private const val GLOSSARY_PATH = "/api/admin/translations/glossary/page"
    }
}
