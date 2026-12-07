package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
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

@DisplayName("관리자 아카이브 학교 API")
class AdminArchiveSchoolApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private val asAdmin = user("1").roles("ADMIN")

    private val asMember = user("2").roles("USER")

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

    @DisplayName("등록은 관리자만 할 수 있고 거절된 요청은 아무것도 저장하지 않는다")
    @Test
    fun createIsAdminOnly() {
        // given
        val body = body()

        // when
        val anonymous = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
        val member = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asMember))
        val afterRejected = schoolCount()
        val admin = create(body)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(0, afterRejected)
        admin
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.name").value("한빛예술학교 정규 과정"))
            .andExpect(jsonPath("$.region").value("seoul"))
            .andExpect(jsonPath("$.tuition").value(1_800_000))
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.terms.length()").value(1))
            .andExpect(jsonPath("$.terms[0].season").value("spring"))
        assertEquals(1, schoolCount())
        assertEquals(1, termCount())
    }

    @DisplayName("조회·수정·삭제도 관리자만 할 수 있다")
    @Test
    fun readUpdateDeleteAreAdminOnly() {
        // given
        val id = createdId()

        // when
        val anonymousRead = mockMvc.perform(get("$PATH/$id"))
        val memberRead = mockMvc.perform(get("$PATH/$id").with(asMember))
        val memberList = mockMvc.perform(get(PATH).with(asMember))
        val memberUpdate = mockMvc.perform(update(id, body(tuition = "1")).with(asMember))
        val anonymousDelete = mockMvc.perform(delete("$PATH/$id"))
        val memberDelete = mockMvc.perform(delete("$PATH/$id").with(asMember))

        // then
        anonymousRead.andExpect(status().isUnauthorized)
        memberRead.andExpect(status().isForbidden)
        memberList.andExpect(status().isForbidden)
        memberUpdate.andExpect(status().isForbidden)
        anonymousDelete.andExpect(status().isUnauthorized)
        memberDelete.andExpect(status().isForbidden)
        assertEquals(1_800_000L, storedTuition(id))
        assertEquals(1, schoolCount())
    }

    @DisplayName("마크다운 글과 여러 언어 이름을 저장한 그대로 돌려준다")
    @Test
    fun keepsMarkdownAsWritten() {
        // given
        val name = "한빛 😀 日本語 中文 İ"
        val id = createdId(body(name = name, intro = ArchiveSchoolFixtures.MARKDOWN))

        // when
        val result = mockMvc.perform(get("$PATH/$id").with(asAdmin))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.name").value(name))
            .andExpect(jsonPath("$.intro").value(ArchiveSchoolFixtures.MARKDOWN))
        assertEquals(
            ArchiveSchoolFixtures.MARKDOWN,
            jdbcTemplate.queryForObject("select intro from archive_schools where id = ?", String::class.java, id),
        )
    }

    @DisplayName("이름 120자는 저장되고 121자는 400 ARCHIVE_SCHOOL_INVALID 이며 저장되지 않는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("가", "😀", "あ", "中")
    fun nameBoundaryIsStoredOrRejected(unit: String) {
        // given
        val atLimit = unit.repeat(120)

        // when
        val accepted = create(body(name = atLimit))
        val rejected = create(body(name = atLimit + unit))

        // then
        accepted.andExpect(status().isCreated).andExpect(jsonPath("$.name").value(atLimit))
        rejected
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_INVALID"))
        assertEquals(1, schoolCount())
        assertEquals(atLimit, jdbcTemplate.queryForObject("select name from archive_schools", String::class.java))
    }

    @DisplayName("규칙 하나를 어긴 등록은 400 ARCHIVE_SCHOOL_INVALID 이고 학교와 학기를 저장하지 않는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        "tuition, -1",
        "tuition, 2000000001",
        "applicationFee, -1",
        "applyEndsAt, 2027-01-09",
        "region, jeju",
        "termEndsAt, 2027-03-01",
        "termSeason, autumn",
        "perk, unknown",
    )
    fun rejectsOneBrokenRule(
        field: String,
        value: String,
    ) {
        // given
        val body =
            when (field) {
                "tuition" -> body(tuition = value)
                "applicationFee" -> body(applicationFee = value)
                "applyEndsAt" -> body(applyEndsAt = value)
                "region" -> body(region = value)
                "termEndsAt" -> body(termEndsAt = value)
                "termSeason" -> body(termSeason = value)
                else -> body(perk = value)
            }

        // when
        val result = create(body)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_INVALID"))
        assertEquals(0, schoolCount())
        assertEquals(0, termCount())
    }

    @DisplayName("규칙을 어긴 수정은 앞의 값을 그대로 둔다")
    @Test
    fun rejectedUpdateKeepsStoredValues() {
        // given
        val id = createdId()

        // when
        val result = mockMvc.perform(update(id, body(tuition = "-1", name = "바뀐 이름")).with(asAdmin))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_INVALID"))
        assertEquals(1_800_000L, storedTuition(id))
        assertEquals(
            "한빛예술학교 정규 과정",
            jdbcTemplate.queryForObject("select name from archive_schools", String::class.java),
        )
        assertEquals(1L, storedVersion(id))
    }

    @DisplayName("수정은 버전을 1 올리고 같은 내용의 수정은 올리지 않는다")
    @Test
    fun updateBumpsVersionOnlyWhenChanged() {
        // given
        val id = createdId()

        // when
        val same = mockMvc.perform(update(id, body()).with(asAdmin))
        val changed = mockMvc.perform(update(id, body(tuition = "1900000")).with(asAdmin))

        // then
        same.andExpect(status().isOk).andExpect(jsonPath("$.version").value(1))
        changed
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.version").value(2))
            .andExpect(jsonPath("$.tuition").value(1_900_000))
        assertEquals(2L, storedVersion(id))
        assertEquals(1_900_000L, storedTuition(id))
    }

    @DisplayName("학기를 바꾸면 빠진 학기는 지워지고 남은 학기는 날짜가 바뀌며 새 학기가 더해진다")
    @Test
    fun updateReplacesTerms() {
        // given
        val id = createdId(body(extraTerm = term(2027, "summer", "2027-06-01", "2027-08-10")))
        val next =
            body(
                termStartsAt = "2027-03-09",
                extraTerm = term(2027, "fall", "2027-09-01", "2027-11-20"),
            )

        // when
        val result = mockMvc.perform(update(id, next).with(asAdmin))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.terms.length()").value(2))
            .andExpect(jsonPath("$.terms[0].season").value("spring"))
            .andExpect(jsonPath("$.terms[0].startsAt").value("2027-03-09"))
            .andExpect(jsonPath("$.terms[1].season").value("fall"))
        assertEquals(
            listOf("FALL", "SPRING"),
            jdbcTemplate.queryForList("select season from archive_school_terms order by season", String::class.java),
        )
    }

    @DisplayName("학교를 지우면 학기도 함께 지워진다")
    @Test
    fun deleteRemovesTerms() {
        // given
        val id = createdId()

        // when
        val result = mockMvc.perform(delete("$PATH/$id").with(asAdmin))
        val again = mockMvc.perform(get("$PATH/$id").with(asAdmin))

        // then
        result.andExpect(status().isNoContent)
        again
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
        assertEquals(0, schoolCount())
        assertEquals(0, termCount())
    }

    @DisplayName("없는 학교의 수정과 삭제는 404 ARCHIVE_SCHOOL_NOT_FOUND 다")
    @Test
    fun unknownSchoolIsNotFound() {
        // given
        val unknown = 999_999_999L

        // when
        val updated = mockMvc.perform(update(unknown, body()).with(asAdmin))
        val deleted = mockMvc.perform(delete("$PATH/$unknown").with(asAdmin))

        // then
        updated.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
        deleted.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
    }

    @DisplayName("목록은 새로 등록한 학교가 먼저 오고 쪽을 넘기면 다음 학교가 온다")
    @Test
    fun listIsPagedNewestFirst() {
        // given
        val first = createdId(body(name = "첫 학교"))
        val second = createdId(body(name = "둘째 학교"))
        val third = createdId(body(name = "셋째 학교"))

        // when
        val pageOne = mockMvc.perform(get(PATH).param("size", "2").with(asAdmin))
        val pageTwo = mockMvc.perform(get(PATH).param("page", "2").param("size", "2").with(asAdmin))
        val beyond = mockMvc.perform(get(PATH).param("page", "3").param("size", "2").with(asAdmin))

        // then
        pageOne
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalCount").value(3))
            .andExpect(jsonPath("$.items.length()").value(2))
            .andExpect(jsonPath("$.items[0].id").value(third))
            .andExpect(jsonPath("$.items[1].id").value(second))
        pageTwo
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].id").value(first))
            .andExpect(jsonPath("$.page").value(2))
        beyond.andExpect(status().isOk).andExpect(jsonPath("$.items.length()").value(0))
    }

    private fun create(body: String): ResultActions =
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))

    private fun update(
        id: Long,
        body: String,
    ) = put("$PATH/$id").contentType(MediaType.APPLICATION_JSON).content(body)

    private fun createdId(body: String = body()): Long {
        val response = create(body).andExpect(status().isCreated).andReturn().response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun schoolCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_schools", Int::class.java)!!

    private fun termCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_school_terms", Int::class.java)!!

    private fun storedTuition(id: Long): Long =
        jdbcTemplate.queryForObject("select tuition from archive_schools where id = ?", Long::class.java, id)!!

    private fun storedVersion(id: Long): Long =
        jdbcTemplate.queryForObject("select version from archive_schools where id = ?", Long::class.java, id)!!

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
        private const val PATH = "/admin/archive/schools"
    }
}
