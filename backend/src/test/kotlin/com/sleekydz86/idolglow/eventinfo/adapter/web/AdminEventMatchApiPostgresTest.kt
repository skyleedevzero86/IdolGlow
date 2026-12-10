package com.sleekydz86.idolglow.eventinfo.adapter.web

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSourceRefPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventPerformanceMatcher
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID

@DisplayName("관리자 공연 매칭 검토 API")
class AdminEventMatchApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var eventSourceRefPort: EventSourceRefPort

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    private val token: String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(TOKEN_LENGTH)

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        jdbcTemplate.update("delete from event_source_ref where match_status in ('CANDIDATE', 'CONFLICT')")
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from event_source_ref where source_id like ?", "%$token%")
    }

    @DisplayName("M1 M2 M3 검토 대기 21건은 1쪽 20건, 2쪽 1건, 3쪽 빈 목록이고 전체 건수는 늘 21이며 확정된 원본은 나오지 않는다")
    @Test
    fun pagesOfTwentyWithTotalCount() {
        // given
        repeat(OPEN_COUNT) { index ->
            val status = if (index % 2 == 0) EventMatchStatus.CONFLICT else EventMatchStatus.CANDIDATE
            save(sourceId(index), status, "대기 공연 $index")
        }
        save("confirmed-$token", EventMatchStatus.CONFIRMED, "확정 공연")
        val admin = member(UserRole.ADMIN)

        // when
        val first = json(mockMvc.perform(get(LIST).auth(admin)).andExpect(status().isOk))
        val second = json(mockMvc.perform(get(LIST).param("page", "2").auth(admin)).andExpect(status().isOk))
        val third = json(mockMvc.perform(get(LIST).param("page", "3").auth(admin)).andExpect(status().isOk))

        // then
        assertEquals((0 until PAGE_SIZE).map(::sourceId), contentIds(first))
        assertEquals(listOf(sourceId(PAGE_SIZE)), contentIds(second))
        assertEquals(emptyList<String>(), contentIds(third))
        val totals = listOf(first, second, third).map { it.get("totalCount").asInt() }
        assertEquals(listOf(OPEN_COUNT, OPEN_COUNT, OPEN_COUNT), totals)
        assertEquals(PAGE_SIZE, first.get("size").asInt())
        assertEquals(2, second.get("page").asInt())
    }

    @DisplayName("M3 쪽 번호가 1보다 작으면 400 BAD_REQUEST 이다")
    @ParameterizedTest(name = "page={0}")
    @ValueSource(strings = ["0", "-1"])
    fun pageBelowOneIsRejected(page: String) {
        // given
        val admin = member(UserRole.ADMIN)

        // when
        val response = mockMvc.perform(get(LIST).param("page", page).auth(admin))

        // then
        response
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("$.message").value("쪽 번호는 1 이상이어야 합니다. page=$page"))
    }

    @DisplayName("M4 M11 한글·일본어·중국어 제목의 두 원본을 비교하면 값이 그대로 나오고 같은 제목·겹치는 기간·같은 장소가 모두 참이다")
    @Test
    fun comparisonKeepsMultilingualText() {
        // given
        val title = "별빛 콘서트 星の光 星光演唱会 $token"
        val venue = "예술의전당 芸術の殿堂 艺术殿堂"
        save("left-$token", EventMatchStatus.CONFLICT, title, venue)
        save("right-$token", EventMatchStatus.CANDIDATE, title, venue)
        val admin = member(UserRole.ADMIN)

        // when
        val response =
            mockMvc.perform(
                compare("TOUR_API|left-$token", "TOUR_API|right-$token").auth(admin),
            )
        val listed = json(mockMvc.perform(get(LIST).auth(admin)))

        // then
        val body = json(response.andExpect(status().isOk))
        assertEquals(listOf(title, title), listOf("left", "right").map { body.get(it).get("title").asString() })
        assertEquals(venue, body.get("left").get("venue").asString())
        assertEquals("2026-11-01", body.get("left").get("startDate").asString())
        assertEquals(
            listOf(true, true, true),
            listOf("sameNormalizedTitle", "periodsOverlap", "sameVenue").map { body.get(it).asBoolean() },
        )
        assertTrue(body.get("reason").asString().isNotBlank())
        assertEquals(listOf(title, title), items(listed).map { it.get("title").asString() })
    }

    @DisplayName("M5 비교 대상의 형식이 틀리거나 없는 원본이면 400 BAD_REQUEST 이다")
    @ParameterizedTest(name = "left={0}")
    @ValueSource(strings = ["TOUR_API", "|only-id", "TOUR_API|", "TOUR_API|없는-원본"])
    fun badComparisonTargetIsRejected(left: String) {
        // given
        save("right-$token", EventMatchStatus.CONFLICT, "비교 공연")
        val admin = member(UserRole.ADMIN)

        // when
        val response = mockMvc.perform(compare(left, "TOUR_API|right-$token").auth(admin))

        // then
        response.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
    }

    @DisplayName("M6 ADMIN 이 아닌 회원은 목록과 비교 모두 403 FORBIDDEN 이다")
    @ParameterizedTest(name = "role={0}")
    @EnumSource(value = UserRole::class, names = ["USER", "OPERATOR", "APPROVER"])
    fun nonAdminIsForbidden(role: UserRole) {
        // given
        save("left-$token", EventMatchStatus.CONFLICT, "권한 공연")
        val actor = member(role)

        // when
        val list = mockMvc.perform(get(LIST).auth(actor))
        val compare =
            mockMvc.perform(
                compare("TOUR_API|left-$token", "TOUR_API|left-$token").auth(actor),
            )

        // then
        list.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"))
        compare.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"))
    }

    @DisplayName("M6 로그인하지 않으면 목록과 비교 모두 401 이다")
    @Test
    fun anonymousIsUnauthorized() {
        // given
        save("left-$token", EventMatchStatus.CONFLICT, "권한 공연")

        // when
        val list = mockMvc.perform(get(LIST))
        val compare = mockMvc.perform(compare("TOUR_API|left-$token", "TOUR_API|left-$token"))

        // then
        list.andExpect(status().isUnauthorized)
        compare.andExpect(status().isUnauthorized)
    }

    @DisplayName("M7 GraphQL 조회 두 개는 ADMIN 에게 REST 와 같은 값을 준다")
    @Test
    fun graphqlMatchesRest() {
        // given
        save("left-$token", EventMatchStatus.CONFLICT, "그래프 공연 $token", "세종문화회관")
        save("right-$token", EventMatchStatus.CANDIDATE, "그래프 공연 $token", "국립극장")
        val admin = member(UserRole.ADMIN)

        // when
        val listed = graphql(CONFLICTS_QUERY, admin).get("data").get("adminEventMatchConflicts")
        val compared = graphql(comparisonQuery(), admin).get("data").get("adminEventMatchComparison")
        val restList = json(mockMvc.perform(get(LIST).auth(admin)))
        val restCompare =
            json(
                mockMvc.perform(
                    compare("TOUR_API|left-$token", "TOUR_API|right-$token").auth(admin),
                ),
            )

        // then
        assertEquals(2, listed.get("totalCount").asInt())
        assertEquals(contentIds(restList), contentIds(listed))
        assertEquals(restCompare.get("reason").asString(), compared.get("reason").asString())
        assertEquals(restCompare.get("left").get("title").asString(), compared.get("left").get("title").asString())
        assertTrue(compared.get("sameNormalizedTitle").asBoolean())
        assertFalse(compared.get("sameVenue").asBoolean())
    }

    @DisplayName("M7 GraphQL 조회 두 개는 일반 회원에게 FORBIDDEN, 비로그인에게 UNAUTHORIZED 분류의 오류를 주고 값은 주지 않는다")
    @Test
    fun graphqlRejectsNonAdmin() {
        // given
        save("left-$token", EventMatchStatus.CONFLICT, "그래프 공연 $token")
        save("right-$token", EventMatchStatus.CANDIDATE, "그래프 공연 $token")
        val member = member(UserRole.USER)

        // when
        val results =
            listOf(CONFLICTS_QUERY, comparisonQuery()).flatMap { query ->
                listOf(graphql(query, member), graphql(query, null))
            }

        // then
        assertEquals(
            listOf("FORBIDDEN", "UNAUTHORIZED", "FORBIDDEN", "UNAUTHORIZED"),
            results.map { extension(it, "classification") },
        )
        assertTrue(results.all { it.get("data") == null || it.get("data").isNull })
    }

    @DisplayName("M3 GraphQL 쪽 번호 0 은 BAD_REQUEST 오류이다")
    @Test
    fun graphqlPageZeroIsRejected() {
        // given
        val admin = member(UserRole.ADMIN)

        // when
        val result = graphql("{ adminEventMatchConflicts(page: 0) { totalCount } }", admin)

        // then
        assertEquals("BAD_REQUEST", extension(result, "errorCode"))
    }

    private fun comparisonQuery(): String =
        """{ adminEventMatchComparison(left: "TOUR_API|left-$token", right: "TOUR_API|right-$token") """ +
            "{ left { title } sameNormalizedTitle periodsOverlap sameVenue reason } }"

    private fun extension(
        body: JsonNode,
        name: String,
    ): String =
        body
            .get("errors")
            .get(0)
            .get("extensions")
            .get(name)
            .asString()

    private fun contentIds(body: JsonNode): List<String> = items(body).map { it.get("contentId").asString() }

    private fun items(body: JsonNode): List<JsonNode> {
        val array = body.get("items")
        return (0 until array.size()).map { array.get(it) }
    }

    private fun sourceId(index: Int): String = "open-$token-${index.toString().padStart(2, '0')}"

    private fun save(
        sourceId: String,
        status: EventMatchStatus,
        title: String,
        venue: String = "예술의전당",
    ) {
        eventSourceRefPort.save(
            EventSourceRef(
                source = "TOUR_API",
                sourceId = sourceId,
                matchStatus = status,
                matchScore = EventPerformanceMatcher.CANDIDATE_SCORE,
                rawHash = "hash",
                title = title,
                startDate = START,
                endDate = END,
                venue = venue,
            ),
        )
    }

    private fun member(role: UserRole): User {
        val suffix = UUID.randomUUID().toString().take(TOKEN_LENGTH)
        val user = User(email = "em$suffix@test.com", nickname = Nickname.of("e$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun MockHttpServletRequestBuilder.auth(user: User): MockHttpServletRequestBuilder =
        header(HttpHeaders.AUTHORIZATION, "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}")

    private fun graphql(
        query: String,
        user: User?,
    ): JsonNode {
        val builder =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { builder.auth(it) }
        val result = mockMvc.perform(builder)
        val mvcResult = result.andReturn()
        val finished = if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
        return json(finished)
    }

    private fun json(result: ResultActions): JsonNode =
        objectMapper.readTree(result.andReturn().response.contentAsString)

    private fun compare(
        left: String,
        right: String,
    ): MockHttpServletRequestBuilder = get(COMPARE).param("left", left).param("right", right)

    companion object {
        private const val LIST = "/api/admin/event-matches"
        private const val COMPARE = "/api/admin/event-matches/compare"
        private const val CONFLICTS_QUERY = "{ adminEventMatchConflicts { totalCount items { contentId title } } }"
        private const val OPEN_COUNT = 21
        private const val PAGE_SIZE = 20
        private const val TOKEN_LENGTH = 8
        private val START: LocalDate = LocalDate.of(2026, 11, 1)
        private val END: LocalDate = LocalDate.of(2026, 11, 3)
    }
}
