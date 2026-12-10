package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper

@DisplayName("회원용 아카이브 학교 조회 API")
class ArchiveSchoolPublicApiPostgresTest : PostgresIntegrationTest() {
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
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    @DisplayName("M1 로그인하지 않아도 학교 목록과 학교 하나를 읽는다")
    @Test
    fun anonymousReadsSchools() {
        // given
        val firstId = createdId(body(name = "한빛예술학교 정규 과정 😀 日本語 中文"))
        val secondId = createdId(body(name = "두 번째 학교", region = "busan"))

        // when
        val list = mockMvc.perform(get(PATH))
        val one = mockMvc.perform(get("$PATH/$firstId"))

        // then
        list
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalCount").value(2))
            .andExpect(jsonPath("$.items.length()").value(2))
            .andExpect(jsonPath("$.items[?(@.id == $secondId)].region").value("busan"))
        one
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(firstId))
            .andExpect(jsonPath("$.name").value("한빛예술학교 정규 과정 😀 日本語 中文"))
            .andExpect(jsonPath("$.tuition").value(1_800_000))
            .andExpect(jsonPath("$.terms.length()").value(1))
            .andExpect(jsonPath("$.intro").value("소개"))
    }

    @DisplayName("M2 없는 학교는 404 ARCHIVE_SCHOOL_NOT_FOUND 다")
    @Test
    fun missingSchoolIsNotFound() {
        // given
        val missingId = createdId() + 1

        // when
        val result = mockMvc.perform(get("$PATH/$missingId"))

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
    }

    @DisplayName("M3 로그인하지 않은 등록·수정·삭제는 회원용 주소와 관리자 주소 모두 401 이고 학교는 그대로다")
    @Test
    fun anonymousCannotChangeSchools() {
        // given
        val id = createdId()
        val body = body(name = "바꾼 이름")

        // when
        val posted = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
        val replaced = mockMvc.perform(put("$PATH/$id").contentType(MediaType.APPLICATION_JSON).content(body))
        val removed = mockMvc.perform(delete("$PATH/$id"))
        val adminList = mockMvc.perform(get(ADMIN_PATH))
        val adminRemoved = mockMvc.perform(delete("$ADMIN_PATH/$id"))

        // then
        posted.andExpect(status().isUnauthorized)
        replaced.andExpect(status().isUnauthorized)
        removed.andExpect(status().isUnauthorized)
        adminList.andExpect(status().isUnauthorized)
        adminRemoved.andExpect(status().isUnauthorized)
        assertEquals(listOf("한빛예술학교 정규 과정"), storedNames())
    }

    @DisplayName("M4 로그인하지 않아도 GraphQL 로 학교 목록과 학교 하나를 읽는다")
    @Test
    fun anonymousReadsSchoolsByGraphQl() {
        // given
        val firstId = createdId(body(name = "한빛예술학교 정규 과정 😀 日本語 中文"))
        createdId(body(name = "두 번째 학교", region = "busan"))

        // when
        val list = graphql("{ archiveSchools(page: 1, size: 1) { totalCount page size items { name } } }")
        val one =
            graphql(
                "{ archiveSchool(id: \"$firstId\") { id name region tuition applyStartsAt status partner " +
                    "terms { year season startsAt endsAt } perks imageUrls intro version } }",
            )

        // then
        list
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.archiveSchools.totalCount").value(2))
            .andExpect(jsonPath("$.data.archiveSchools.size").value(1))
            .andExpect(jsonPath("$.data.archiveSchools.items.length()").value(1))
        one
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.archiveSchool.id").value(firstId.toString()))
            .andExpect(jsonPath("$.data.archiveSchool.name").value("한빛예술학교 정규 과정 😀 日本語 中文"))
            .andExpect(jsonPath("$.data.archiveSchool.region").value("seoul"))
            .andExpect(jsonPath("$.data.archiveSchool.tuition").value(1_800_000))
            .andExpect(jsonPath("$.data.archiveSchool.applyStartsAt").value("2027-01-10"))
            .andExpect(jsonPath("$.data.archiveSchool.partner").value(true))
            .andExpect(jsonPath("$.data.archiveSchool.terms[0].season").value("spring"))
            .andExpect(jsonPath("$.data.archiveSchool.terms[0].startsAt").value("2027-03-02"))
            .andExpect(jsonPath("$.data.archiveSchool.perks[0]").value("housing"))
            .andExpect(jsonPath("$.data.archiveSchool.intro").value("소개"))
    }

    @DisplayName("M5 GraphQL 로 없는 학교를 읽으면 ARCHIVE_SCHOOL_NOT_FOUND 오류다")
    @Test
    fun missingSchoolIsNotFoundByGraphQl() {
        // given
        val missingId = createdId() + 1

        // when
        val result = graphql("{ archiveSchool(id: \"$missingId\") { id } }")

        // then
        result
            .andExpect(jsonPath("$.errors[0].extensions.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
            .andExpect(jsonPath("$.errors[0].extensions.status").value(404))
            .andExpect(jsonPath("$.data.archiveSchool").doesNotExist())
    }

    private fun graphql(query: String): ResultActions {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val result = mockMvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content))
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun createdId(body: String = body()): Long {
        val response =
            mockMvc
                .perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))
                .andExpect(status().isCreated)
                .andReturn()
                .response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun storedNames(): List<String> =
        jdbcTemplate.queryForList("select name from archive_schools order by id", String::class.java)

    private fun term(
        year: Int,
        season: String,
        startsAt: String,
        endsAt: String,
    ): Map<String, Any> = mapOf("year" to year, "season" to season, "startsAt" to startsAt, "endsAt" to endsAt)

    @Suppress("LongParameterList")
    private fun body(
        name: String = "한빛예술학교 정규 과정",
        region: String = "seoul",
        tuition: String = "1800000",
        applicationFee: String = "60000",
        applyEndsAt: String = "2027-02-10",
        termStartsAt: String = "2027-03-02",
        termEndsAt: String = "2027-05-20",
        termSeason: String = "spring",
        perk: String = "housing",
        intro: String = "소개",
        extraTerm: Map<String, Any>? = null,
    ): String =
        objectMapper.writeValueAsString(
            mapOf(
                "name" to name,
                "region" to region,
                "course" to "regular",
                "classTime" to "morning",
                "tuition" to tuition.toLong(),
                "applicationFee" to applicationFee.toLong(),
                "applyStartsAt" to "2027-01-10",
                "applyEndsAt" to applyEndsAt,
                "terms" to listOfNotNull(term(2027, termSeason, termStartsAt, termEndsAt), extraTerm),
                "perks" to listOf(perk),
                "features" to listOf("certified"),
                "benefits" to listOf("noFee"),
                "imageUrls" to listOf("https://example.com/school.jpg"),
                "partner" to true,
                "intro" to intro,
            ),
        )

    companion object {
        private const val PATH = "/api/idolglow/archive/schools"
        private const val ADMIN_PATH = "/admin/archive/schools"
    }
}
