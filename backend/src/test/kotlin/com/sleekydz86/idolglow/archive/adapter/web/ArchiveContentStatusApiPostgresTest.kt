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
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.request.RequestPostProcessor
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("아카이브 학교·안내 장소 공개 상태")
class ArchiveContentStatusApiPostgresTest : PostgresIntegrationTest() {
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
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from archive_guide_places")
    }

    @DisplayName("숨긴 학교는 회원 목록·단건·GraphQL 에서 빠지고 관리자 목록에는 남으며 DELETED 이벤트를 남긴다")
    @Test
    fun hiddenSchoolLeavesPublicReads() {
        // given
        val shownId = createSchool("공개 학교 日本語")
        val hiddenId = createSchool("숨길 학교 中文 😀")

        // when
        val changed = changeStatus(SCHOOL_ADMIN, hiddenId, "HIDDEN", asAdmin)

        // then
        changed
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.contentStatus").value("HIDDEN"))
            .andExpect(jsonPath("$.version").value(2))
        mockMvc
            .perform(get(SCHOOL_PUBLIC))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalCount").value(1))
            .andExpect(jsonPath("$.items[0].id").value(shownId))
        mockMvc
            .perform(get("$SCHOOL_PUBLIC/$hiddenId"))
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_SCHOOL_NOT_FOUND"))
        mockMvc.perform(get(SCHOOL_ADMIN).with(asAdmin)).andExpect(jsonPath("$.totalCount").value(2))
        val graph = graphql("{ archiveSchool(id: $hiddenId) { id } }", null)
        assertTrue(graph.path("errors").isArray && !graph.path("errors").isEmpty, graph.toString())
        assertEquals(listOf("CREATED", "DELETED"), events("SCHOOL", hiddenId))
        assertEquals(2L, lastEventVersion("SCHOOL", hiddenId))
    }

    @DisplayName("다시 공개하면 회원 화면에 돌아오고 UPDATED 이벤트를 남긴다")
    @Test
    fun republishedSchoolReturns() {
        // given
        val id = createSchool("다시 공개할 학교")
        changeStatus(SCHOOL_ADMIN, id, "DRAFT", asAdmin).andExpect(status().isOk)

        // when
        changeStatus(SCHOOL_ADMIN, id, "PUBLISHED", asAdmin).andExpect(status().isOk)

        // then
        mockMvc
            .perform(get("$SCHOOL_PUBLIC/$id"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.contentStatus").value("PUBLISHED"))
        assertEquals(listOf("CREATED", "DELETED", "UPDATED"), events("SCHOOL", id))
        assertEquals(3L, schoolVersion(id))
    }

    @DisplayName("같은 상태로 바꾸면 버전과 이벤트가 그대로다")
    @Test
    fun sameStatusIsNoOp() {
        // given
        val id = createSchool("그대로인 학교")

        // when
        changeStatus(SCHOOL_ADMIN, id, "PUBLISHED", asAdmin).andExpect(status().isOk)

        // then
        assertEquals(1L, schoolVersion(id))
        assertEquals(listOf("CREATED"), events("SCHOOL", id))
    }

    @DisplayName("목록 밖 상태 값은 400 이고 아무것도 바꾸지 않는다")
    @Test
    fun unknownStatusRejected() {
        // given
        val id = createSchool("상태 값 검사 학교")

        // when
        val lower = changeStatus(SCHOOL_ADMIN, id, "hidden", asAdmin)
        val turkish = changeStatus(SCHOOL_ADMIN, id, "HİDDEN", asAdmin)

        // then
        listOf(lower, turkish).forEach {
            it
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CONTENT_STATUS_INVALID"))
        }
        assertEquals("PUBLISHED", schoolStatus(id))
        assertEquals(1L, schoolVersion(id))
    }

    @DisplayName("비로그인은 401, 일반 회원은 403 이고 GraphQL 변경도 거절하며 상태는 그대로다")
    @Test
    fun onlyAdminChangesStatus() {
        // given
        val schoolId = createSchool("권한 검사 학교")
        val placeId = createPlace("authCheck")

        // when
        val anonymous = changeStatus(SCHOOL_ADMIN, schoolId, "HIDDEN", null)
        val member = changeStatus(SCHOOL_ADMIN, schoolId, "HIDDEN", asMember)
        val memberPlace = changeStatus(PLACE_ADMIN, placeId, "HIDDEN", asMember)
        val memberGraph = graphql(statusMutation("changeArchiveGuidePlaceStatus", placeId, "id"), asMember)
        val anonymousGraph = graphql(statusMutation("changeArchiveSchoolStatus", schoolId, "id"), null)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        memberPlace.andExpect(status().isForbidden)
        val memberResult = memberGraph.path("data").path("changeArchiveGuidePlaceStatus")
        assertTrue(memberResult.asString("").isEmpty(), memberGraph.toString())
        assertTrue(hasErrors(memberGraph), memberGraph.toString())
        assertTrue(hasErrors(anonymousGraph), anonymousGraph.toString())
        assertEquals("PUBLISHED", schoolStatus(schoolId))
        assertEquals("PUBLISHED", placeStatus(placeId))
    }

    @DisplayName("장소 등록·수정·숨김·삭제는 GUIDE_PLACE 이벤트를 남기고 숨긴 장소는 회원 목록에서 빠진다")
    @Test
    fun guidePlaceEventsAndPublicFilter() {
        // given
        val keptId = createPlace("keptPlace")
        val placeId = createPlace("hiddenPlace")

        // when
        val graph = graphql(statusMutation("changeArchiveGuidePlaceStatus", placeId, "contentStatus version"), asAdmin)
        val publicList = mockMvc.perform(get(PLACE_PUBLIC).param("kind", "FOOD"))
        val adminList = mockMvc.perform(get(PLACE_ADMIN).param("kind", "FOOD").with(asAdmin))
        mockMvc.perform(delete("$PLACE_ADMIN/$keptId").with(asAdmin))

        // then
        val changedPlace = graph.path("data").path("changeArchiveGuidePlaceStatus")
        assertEquals("HIDDEN", changedPlace.path("contentStatus").asString())
        publicList.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].code").value("keptPlace"))
        adminList.andExpect(jsonPath("$.length()").value(2))
        assertEquals(listOf("CREATED", "DELETED"), events("GUIDE_PLACE", placeId))
        assertEquals(listOf("CREATED", "DELETED"), events("GUIDE_PLACE", keptId))
        assertEquals(2L, lastEventVersion("GUIDE_PLACE", keptId))
    }

    @DisplayName("초안·숨김으로 등록한 장소는 공개 목록에 없고 공개 이벤트를 남기지 않으며 공개로 바꾸면 UPDATED 를 남긴다")
    @Test
    fun nonPublishedCreateStaysPrivate() {
        // given
        val draftId = createPlace("draftPlace", "DRAFT")
        val hiddenId = createPlace("hiddenOnCreate", "HIDDEN")

        // when
        val publicList = mockMvc.perform(get(PLACE_PUBLIC).param("kind", "FOOD"))
        changeStatus(PLACE_ADMIN, draftId, "PUBLISHED", asAdmin).andExpect(status().isOk)

        // then
        publicList.andExpect(jsonPath("$.length()").value(0))
        assertEquals("HIDDEN", placeStatus(hiddenId))
        assertEquals(emptyList<String>(), events("GUIDE_PLACE", hiddenId))
        assertEquals(listOf("UPDATED"), events("GUIDE_PLACE", draftId))
        assertEquals(2L, lastEventVersion("GUIDE_PLACE", draftId))
    }

    @DisplayName("등록 상태를 비우면 공개로 저장하고 CREATED 를 남기며 목록 밖 값은 400 이고 저장하지 않는다")
    @Test
    fun createStatusDefaultAndValidation() {
        // given
        val defaultId = createPlace("defaultStatus", null)

        // when
        val lower = createPlaceResult("lowerStatus", "draft")
        val turkish = createPlaceResult("turkishStatus", "HİDDEN")

        // then
        assertEquals("PUBLISHED", placeStatus(defaultId))
        assertEquals(listOf("CREATED"), events("GUIDE_PLACE", defaultId))
        listOf(lower, turkish).forEach {
            it
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CONTENT_STATUS_INVALID"))
        }
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java))
    }

    @DisplayName("GraphQL 등록도 상태를 받고 관리자만 할 수 있으며 수정 요청의 상태 값은 무시한다")
    @Test
    fun graphqlCreateStatusAndUpdateIgnoresStatus() {
        // given
        val input = graphqlInput("graphDraft", "DRAFT")
        val mutation = "mutation { createArchiveGuidePlace(input: $input) { id contentStatus } }"
        val keptId = createPlace("keepStatus", null)

        // when
        val member = graphql(mutation, asMember)
        val admin = graphql(mutation, asAdmin)
        val update =
            mockMvc.perform(
                put("$PLACE_ADMIN/$keptId")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(placeBody("keepStatus", "HIDDEN"))
                    .with(asAdmin),
            )

        // then
        assertTrue(hasErrors(member), member.toString())
        assertEquals("DRAFT", admin.path("data").path("createArchiveGuidePlace").path("contentStatus").asString())
        update.andExpect(status().isOk)
        assertEquals("PUBLISHED", placeStatus(keptId))
        assertEquals(2, jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java))
    }

    @DisplayName("이관 대조는 비로그인 401, 일반 회원 403 이고 관리자는 판정과 묶음 해시를 받는다")
    @Test
    fun reconciliationNeedsOperatorRole() {
        // given
        val path = "/admin/archive/imports/reconciliation"

        // when
        val anonymous = mockMvc.perform(get(path))
        val member = mockMvc.perform(get(path).with(asMember))
        val admin = mockMvc.perform(get(path).with(asAdmin))
        val memberGraph = graphql("{ archiveImportReconciliation { bundleHash } }", asMember)
        val adminGraph = graphql("{ archiveImportReconciliation { source counts { verdict count } } }", asAdmin)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        admin
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.source").value("LEGACY_SCREEN_V1"))
            .andExpect(jsonPath("$.rows.length()").value(207))
        assertTrue(memberGraph.path("errors").isArray && !memberGraph.path("errors").isEmpty, memberGraph.toString())
        val reconciliation = adminGraph.path("data").path("archiveImportReconciliation")
        assertEquals("LEGACY_SCREEN_V1", reconciliation.path("source").asString())
    }

    private fun createSchool(name: String): Long {
        val body =
            objectMapper.writeValueAsString(
                mapOf(
                    "name" to name,
                    "region" to "seoul",
                    "course" to "regular",
                    "classTime" to "morning",
                    "tuition" to 1_800_000,
                    "applicationFee" to 60_000,
                    "applyStartsAt" to "2027-01-10",
                    "applyEndsAt" to "2027-02-10",
                    "terms" to
                        listOf(
                            mapOf(
                                "year" to 2027,
                                "season" to "spring",
                                "startsAt" to "2027-03-02",
                                "endsAt" to "2027-05-20",
                            ),
                        ),
                    "perks" to listOf("housing"),
                    "features" to listOf("certified"),
                    "benefits" to listOf("noFee"),
                    "imageUrls" to listOf("https://example.com/school.jpg"),
                    "partner" to true,
                    "intro" to "소개",
                ),
            )
        return createdBy(SCHOOL_ADMIN, body)
    }

    private fun createPlace(
        code: String,
        status: String? = null,
    ): Long = idOf(createPlaceResult(code, status))

    private fun createPlaceResult(
        code: String,
        status: String?,
    ): ResultActions =
        mockMvc.perform(
            post(PLACE_ADMIN).contentType(MediaType.APPLICATION_JSON).content(placeBody(code, status)).with(asAdmin),
        )

    private fun placeBody(
        code: String,
        status: String?,
    ): String =
        objectMapper.writeValueAsString(
            buildMap {
                put("kind", "FOOD")
                put("code", code)
                put("category", "korean")
                put("name", "한옥 밥상 $code")
                put("price", 18_000)
                put("rating", 4.8)
                put("reviewCount", 120)
                put("latitude", 37.5796)
                put("longitude", 126.977)
                put("imageUrls", listOf("https://example.com/food.jpg"))
                put("tags", listOf("jongno"))
                put("displayOrder", 1)
                status?.let { put("status", it) }
            },
        )

    private fun graphqlInput(
        code: String,
        status: String,
    ): String =
        "{ kind: \"FOOD\", code: \"$code\", name: \"한옥 밥상\", price: 18000, rating: 4.8, reviewCount: 1, " +
            "imageUrls: [], tags: [], displayOrder: 1, status: \"$status\" }"

    private fun createdBy(
        path: String,
        body: String,
    ): Long = idOf(mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin)))

    private fun statusMutation(
        field: String,
        id: Long,
        selection: String,
    ): String = "mutation { $field(id: $id, status: \"HIDDEN\") { $selection } }"

    private fun hasErrors(response: JsonNode): Boolean =
        response.path("errors").isArray && !response.path("errors").isEmpty

    private fun idOf(result: ResultActions): Long {
        val response = result.andExpect(status().isCreated).andReturn().response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun changeStatus(
        path: String,
        id: Long,
        value: String,
        actor: RequestPostProcessor?,
    ): ResultActions {
        val request =
            patch("$path/$id/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("status" to value)))
        actor?.let { request.with(it) }
        return mockMvc.perform(request)
    }

    private fun graphql(
        query: String,
        actor: RequestPostProcessor?,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        actor?.let { request.with(it) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun events(
        targetType: String,
        targetId: Long,
    ): List<String> =
        jdbcTemplate.queryForList(
            "select change_type from archive_outbox where target_type = ? and target_id = ? order by id",
            String::class.java,
            targetType,
            targetId,
        )

    private fun lastEventVersion(
        targetType: String,
        targetId: Long,
    ): Long =
        jdbcTemplate.queryForObject(
            "select version from archive_outbox where target_type = ? and target_id = ? order by id desc limit 1",
            Long::class.java,
            targetType,
            targetId,
        )!!

    private fun schoolVersion(id: Long): Long =
        jdbcTemplate.queryForObject("select version from archive_schools where id = ?", Long::class.java, id)!!

    private fun schoolStatus(id: Long): String =
        jdbcTemplate.queryForObject("select status from archive_schools where id = ?", String::class.java, id)!!

    private fun placeStatus(id: Long): String =
        jdbcTemplate.queryForObject("select status from archive_guide_places where id = ?", String::class.java, id)!!

    companion object {
        private const val SCHOOL_PUBLIC = "/api/idolglow/archive/schools"
        private const val SCHOOL_ADMIN = "/admin/archive/schools"
        private const val PLACE_PUBLIC = "/api/idolglow/archive/guide-places"
        private const val PLACE_ADMIN = "/admin/archive/guide-places"
    }
}
