package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("안내 장소 평점·후기 수는 관리자 입력을 받지 않고 저장 값도 내보내지 않는다")
class ArchiveGuidePlaceFiguresIgnoredPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc
    private val asAdmin = user("1").roles("ADMIN")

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
        jdbcTemplate.update("delete from archive_guide_places")
    }

    @DisplayName("등록 요청에 평점·후기 수가 있어도 201 이고 저장 값은 0 이다")
    @Test
    fun createIgnoresFigures() {
        // given
        val body = body(price = 18_000, rating = 4.8, reviewCount = 120)

        // when
        val result =
            mockMvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))

        // then
        result
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.rating").doesNotExist())
            .andExpect(jsonPath("$.reviewCount").doesNotExist())
        assertEquals("0.0|0", storedFigures("hanokTable"))
    }

    @DisplayName("수정 요청의 평점·후기 수는 무시하고 기존 DB 값을 그대로 둔다")
    @Test
    fun updateKeepsStoredFigures() {
        // given
        val id = insertPlace(rating = "4.6", reviewCount = 77)

        // when
        val result =
            mockMvc.perform(
                put("$ADMIN_PATH/$id")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(price = 9_000, rating = 1.0, reviewCount = 3))
                    .with(asAdmin),
            )

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.price").value(9_000))
        assertEquals("4.6|77", storedFigures("hanokTable"))
    }

    @DisplayName("공개 목록은 DB 에 남은 평점·후기 수를 내보내지 않는다")
    @Test
    fun publicListHidesStoredFigures() {
        // given
        insertPlace(rating = "4.9", reviewCount = 139)

        // when
        val result = mockMvc.perform(get(PUBLIC_PATH).param("kind", "FOOD"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].code").value("hanokTable"))
            .andExpect(jsonPath("$[0].rating").doesNotExist())
            .andExpect(jsonPath("$[0].reviewCount").doesNotExist())
    }

    @DisplayName("GraphQL 입력과 조회에는 평점·후기 수 칸이 없어 쓰면 오류이고 저장하지 않는다")
    @Test
    fun graphQlHasNoFigureFields() {
        // given
        insertPlace(rating = "4.9", reviewCount = 139, code = "existing")
        val mutation =
            "mutation(\$input: ArchiveGuidePlaceInput!) { createArchiveGuidePlace(input: \$input) { code } }"
        val input = objectMapper.readValue(body(price = 18_000, rating = 4.8, reviewCount = 120), Map::class.java)

        // when
        val created = graphql(mutation, mapOf("input" to input))
        val queried = graphql("{ archiveGuidePlaces(kind: \"FOOD\") { code rating } }", emptyMap())

        // then
        assertTrue(created.path("errors").isArray && created.path("errors").size() > 0)
        assertTrue(queried.path("errors").isArray && queried.path("errors").size() > 0)
        assertEquals(1, placeCount())
    }

    private fun body(
        price: Int,
        rating: Double,
        reviewCount: Int,
    ): String =
        objectMapper.writeValueAsString(
            mapOf(
                "kind" to "FOOD",
                "code" to "hanokTable",
                "category" to "korean",
                "name" to "한옥 밥상",
                "price" to price,
                "rating" to rating,
                "reviewCount" to reviewCount,
                "imageUrls" to emptyList<String>(),
                "tags" to emptyList<String>(),
                "displayOrder" to 1,
            ),
        )

    private fun insertPlace(
        rating: String,
        reviewCount: Int,
        code: String = "hanokTable",
    ): Long {
        jdbcTemplate.update(
            "insert into archive_guide_places (kind, code, category, name, price, rating, review_count, " +
                "image_urls, tags, display_order, version, status, created_at, updated_at) " +
                "values ('FOOD', ?, 'korean', '한옥 밥상', 18000, cast(? as numeric), ?, '[]', '[]', 1, 1, " +
                "'PUBLISHED', now(), now())",
            code,
            rating,
            reviewCount,
        )
        return jdbcTemplate.queryForObject(
            "select id from archive_guide_places where code = ?",
            Long::class.java,
            code,
        )!!
    }

    private fun storedFigures(code: String): String =
        jdbcTemplate.queryForObject(
            "select rating || '|' || review_count from archive_guide_places where kind = 'FOOD' and code = ?",
            String::class.java,
            code,
        )!!

    private fun placeCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java)!!

    private fun graphql(
        query: String,
        variables: Map<String, Any?>,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query, "variables" to variables))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content).with(asAdmin)
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    companion object {
        private const val ADMIN_PATH = "/admin/archive/guide-places"
        private const val PUBLIC_PATH = "/api/idolglow/archive/guide-places"
    }
}
