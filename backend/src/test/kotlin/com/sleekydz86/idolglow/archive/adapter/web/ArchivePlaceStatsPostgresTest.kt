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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate

@DisplayName("안내 장소 실제 기록 집계와 최근 후기")
class ArchivePlaceStatsPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc
    private val asAdmin = user("1").roles("ADMIN")
    private lateinit var seed: ArchivePlaceSeed

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = ArchivePlaceSeed(jdbcTemplate)
        seed.clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("장소 평점은 연결 상품 후기를 실제 건수로 가중 평균하고 전체 평균은 같은 상품을 한 번만 센다")
    @Test
    fun ratingIsWeightedByRealReviewCount() {
        // given
        val first = seed.product("첫 상품", reviewCount = 2, ratingSum = 9)
        val second = seed.product("둘째 상품", reviewCount = 1, ratingSum = 3)
        seed.link(seed.place("both"), first, second)
        seed.link(seed.place("firstOnly"), first)
        seed.place("noLink")

        // when
        val result = mockMvc.perform(get(STATS_PATH).param("kind", "FOOD"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.rating").value(4.0))
            .andExpect(jsonPath("$.reviewCount").value(3))
            .andExpect(jsonPath("$.places[?(@.code == 'both')].rating").value(4.0))
            .andExpect(jsonPath("$.places[?(@.code == 'both')].reviewCount").value(3))
            .andExpect(jsonPath("$.places[?(@.code == 'firstOnly')].rating").value(4.5))
            .andExpect(jsonPath("$.places[?(@.code == 'noLink')].reviewCount").value(0))
        assertTrue(placeOf(result, "noLink").path("rating").let { it.isMissingNode || it.isNull })
    }

    @DisplayName("예약 수는 결제를 마친 확정 예약만 세고 진행 중 이벤트 할인은 판매 중 상품만 본다")
    @Test
    fun bookedCountAndDiscountUseRealRecords() {
        // given
        val today = LocalDate.now()
        val booked = seed.product("예약 상품")
        val user = seed.user("booker")
        seed.reservation(booked, user, "BOOKED", "SUCCEEDED")
        seed.reservation(booked, user, "BOOKED", "PENDING")
        seed.reservation(booked, user, "CANCELED", "REFUNDED")
        val onSale = seed.product("할인 상품")
        seed.discount(onSale, rate = 15, from = today.minusDays(1), to = today.plusDays(1))
        val ended = seed.product("판매 끝 상품")
        seed.discount(ended, rate = 40, from = today.minusDays(1), to = today.plusDays(1))
        seed.endSale(ended)
        seed.link(seed.place("booked"), booked)
        seed.link(seed.place("discounted"), onSale, ended)

        // when
        val result = mockMvc.perform(get(STATS_PATH).param("kind", "FOOD"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.places[?(@.code == 'booked')].bookedCount").value(1))
            .andExpect(jsonPath("$.places[?(@.code == 'discounted')].discountPercent").value(15))
        assertTrue(placeOf(result, "booked").path("discountPercent").let { it.isMissingNode || it.isNull })
        assertTrue(placeOf(result, "discounted").path("bookedCount").let { it.isMissingNode || it.isNull })
    }

    @DisplayName("최근 후기는 숨긴 후기와 탈퇴 회원 후기를 빼고 작성자를 내보내지 않으며 비공개 장소 상품은 넣지 않는다")
    @Test
    fun recentReviewsSkipHiddenWithdrawnAndPrivate() {
        // given
        val shown = seed.product("공개 장소 상품")
        val hiddenPlaceProduct = seed.product("비공개 장소 상품")
        seed.link(seed.place("shown"), shown)
        seed.link(seed.place("private", status = "HIDDEN"), hiddenPlaceProduct)
        seed.review(shown, seed.user("old"), 5, "오래된 후기", daysAgo = 3)
        seed.review(shown, seed.user("new"), 4, "새 후기", daysAgo = 1)
        seed.review(shown, seed.user("hide"), 1, "숨긴 후기", daysAgo = 0, hidden = true)
        seed.review(shown, seed.user("gone", withdrawn = true), 1, "탈퇴 후기", daysAgo = 0)
        seed.review(hiddenPlaceProduct, seed.user("other"), 2, "비공개 후기", daysAgo = 0)

        // when
        val result = mockMvc.perform(get(REVIEWS_PATH).param("kind", "FOOD"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].content").value("새 후기"))
            .andExpect(jsonPath("$[0].placeCode").value("shown"))
            .andExpect(jsonPath("$[0].userId").doesNotExist())
            .andExpect(jsonPath("$[1].content").value("오래된 후기"))
    }

    @DisplayName("최근 후기 개수는 1~10 이고 벗어나면 400 ARCHIVE_GUIDE_PLACE_INVALID 이다")
    @Test
    fun reviewSizeIsBounded() {
        // given
        seed.place("any")

        // when
        val zero = mockMvc.perform(get(REVIEWS_PATH).param("kind", "FOOD").param("size", "0"))
        val eleven = mockMvc.perform(get(REVIEWS_PATH).param("kind", "FOOD").param("size", "11"))
        val ten = mockMvc.perform(get(REVIEWS_PATH).param("kind", "FOOD").param("size", "10"))

        // then
        zero.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        eleven.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        ten.andExpect(status().isOk)
    }

    @DisplayName("GraphQL 집계와 최근 후기는 로그인 없이 REST 와 같은 값을 준다")
    @Test
    fun graphQlMatchesRest() {
        // given
        val product = seed.product("상품", reviewCount = 2, ratingSum = 9)
        seed.link(seed.place("graph"), product)
        seed.review(product, seed.user("writer"), 5, "좋아요", daysAgo = 0)

        // when
        val stats =
            graphql("{ archiveGuidePlaceStats(kind: \"FOOD\") { rating reviewCount places { code rating } } }", null)
        val reviews = graphql("{ archiveGuidePlaceReviews(kind: \"FOOD\") { placeCode rating content } }", null)

        // then
        val data = stats.path("data").path("archiveGuidePlaceStats")
        assertEquals(4.5, data.path("rating").asDouble())
        assertEquals(2, data.path("reviewCount").asInt())
        val firstReview = reviews.path("data").path("archiveGuidePlaceReviews").path(0)
        assertEquals("graph", firstReview.path("placeCode").asString())
    }

    private fun placeOf(
        result: ResultActions,
        code: String,
    ): JsonNode =
        objectMapper
            .readTree(result.andReturn().response.contentAsString)
            .path("places")
            .first { it.path("code").asString() == code }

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

    companion object {
        private const val STATS_PATH = "/api/idolglow/archive/guide-places/stats"
        private const val REVIEWS_PATH = "/api/idolglow/archive/guide-places/reviews"
    }
}
