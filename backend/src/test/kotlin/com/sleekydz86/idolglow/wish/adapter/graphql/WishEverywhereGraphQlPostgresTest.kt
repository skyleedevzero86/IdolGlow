package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDrawDraft
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("공연·응모 행사 찜과 내 좋아요 GraphQL PostgreSQL")
class WishEverywhereGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var luckyDrawRepository: LuckyDrawJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("K3·결정 7 비로그인이 새 찜 변경을 부르면 오류이고 찜이 생기지 않는다")
    @Test
    fun anonymousMutationsRejected() {
        // given
        val draw = draw()
        val contentId = token()

        // when
        val lucky = graphql("mutation { toggleLuckyDrawWish(luckyDrawId: \"${draw.id}\") { wished } }", null)
        val event = graphql(eventMutation(contentId), null)

        // then
        lucky.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.toggleLuckyDrawWish").doesNotExist())
        event.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.toggleEventInfoWish").doesNotExist())
        assertEquals(0, count("select count(*) from lucky_draw_wishes where lucky_draw_id = ?", draw.id))
        assertEquals(0, count("select count(*) from event_info_wishes where event_key = ?", "KOPIS_PBLPRFR:$contentId"))
    }

    @DisplayName("K3 비로그인이 여러 카드 상태와 내 좋아요를 조회하면 오류이고 데이터를 주지 않는다")
    @Test
    fun anonymousQueriesRejected() {
        // when
        val statuses = graphql("{ wishStatuses(luckyDrawIds: [\"1\"]) { wishedLuckyDrawIds } }", null)
        val likes = graphql("{ myLikes { targetType } }", null)

        // then
        statuses.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.wishStatuses").doesNotExist())
        likes.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.myLikes").doesNotExist())
    }

    @DisplayName("결정 7 회원이 공연·응모 행사를 찜하면 상태·갤러리 결과가 REST 와 같다")
    @Test
    fun memberResultsMatchRest() {
        // given
        val user = fixture.persistUser()
        val draw = draw()
        val contentId = token()

        // when
        val lucky = graphql("mutation { toggleLuckyDrawWish(luckyDrawId: \"${draw.id}\") { wished } }", user)
        val event = graphql(eventMutation(contentId), user)
        val statuses =
            graphql(
                "{ wishStatuses(eventKeys: [\"KOPIS_PBLPRFR:$contentId\"], luckyDrawIds: [\"${draw.id}\"]) " +
                    "{ wishedEventKeys wishedLuckyDrawIds endedLuckyDrawIds } }",
                user,
            )
        val gallery =
            graphql("{ wishGallery { totalElements items { kind productId title eventKey luckyDrawId } } }", user)
        val rest = mockMvc.perform(get("/wishes/page").header(HttpHeaders.AUTHORIZATION, bearer(user)))

        // then
        lucky.andExpect(jsonPath("$.data.toggleLuckyDrawWish.wished").value(true))
        event.andExpect(jsonPath("$.data.toggleEventInfoWish.wished").value(true))
        statuses
            .andExpect(jsonPath("$.data.wishStatuses.wishedEventKeys[0]").value("KOPIS_PBLPRFR:$contentId"))
            .andExpect(jsonPath("$.data.wishStatuses.wishedLuckyDrawIds[0]").value(draw.id.toString()))
            .andExpect(jsonPath("$.data.wishStatuses.endedLuckyDrawIds.length()").value(0))
        gallery
            .andExpect(jsonPath("$.data.wishGallery.totalElements").value(2))
            .andExpect(jsonPath("$.data.wishGallery.items[0].productId").doesNotExist())
        rest.andExpect(jsonPath("$.totalElements").value(2))
    }

    @DisplayName("K3 회원의 myLikes 는 REST 내 좋아요와 같은 줄 수다")
    @Test
    fun myLikesMatchesRest() {
        // given
        val user = fixture.persistUser()

        // when
        val graph = graphql("{ myLikes { targetType targetKey title path } }", user)
        val rest = mockMvc.perform(get("/api/likes/me").header(HttpHeaders.AUTHORIZATION, bearer(user)))

        // then
        graph.andExpect(jsonPath("$.errors").doesNotExist()).andExpect(jsonPath("$.data.myLikes.length()").value(0))
        rest.andExpect(jsonPath("$.length()").value(0))
    }

    private fun eventMutation(contentId: String): String =
        "mutation { toggleEventInfoWish(input: { source: \"KOPIS_PBLPRFR\", contentId: \"$contentId\", " +
            "title: \"GraphQL 공연\", endDate: \"20991231\" }) { wished } }"

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun draw(): LuckyDraw {
        val endsAt = LocalDateTime.now().plusDays(2)
        return luckyDrawRepository.save(
            LuckyDraw.create(LuckyDrawDraft("응모 ${token()}", "경품", "설명", 1, endsAt.minusDays(3), endsAt, endsAt)),
        )
    }

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args) ?: 0

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private fun token(): String {
        val raw = UUID.randomUUID().toString()
        return "PF" + raw.replace("-", "").take(10)
    }
}
