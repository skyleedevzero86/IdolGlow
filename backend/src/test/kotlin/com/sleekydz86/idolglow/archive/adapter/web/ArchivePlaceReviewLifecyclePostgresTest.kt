package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.review.application.ProductReviewCommandService
import com.sleekydz86.idolglow.review.application.dto.CreateProductReviewCommand
import com.sleekydz86.idolglow.review.application.dto.UpdateProductReviewCommand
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("안내 장소 집계의 후기 변경 반영과 관리자 읽기 전용 조회")
class ArchivePlaceReviewLifecyclePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var productReviewCommandService: ProductReviewCommandService

    private lateinit var mockMvc: MockMvc
    private lateinit var seed: ArchivePlaceSeed
    private val asAdmin = user("1").roles("ADMIN")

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

    @DisplayName("후기 등록·수정·숨김·삭제가 관리자 장소 집계와 공개 집계에 바로 반영되고 저장된 평점·후기 수는 그대로 남는다")
    @Test
    fun reviewChangesAreReflected() {
        // given
        val product = seed.product("생애 상품")
        val place = seed.place("life")
        seed.link(place, product)
        val first = seed.user("첫 회원")
        val second = seed.user("둘째 회원")
        val firstReservation = seed.reservation(product, first, "BOOKED", "SUCCEEDED", visitDaysAgo = 1)
        val secondReservation = seed.reservation(product, second, "BOOKED", "SUCCEEDED", visitDaysAgo = 1)
        val snapshots = mutableListOf(adminStat(place))

        // when
        val firstReview = create(product, first, firstReservation, 5)
        snapshots += adminStat(place)
        val secondReview = create(product, second, secondReservation, 3)
        snapshots += adminStat(place)
        productReviewCommandService.updateReview(
            UpdateProductReviewCommand(product, secondReview, second, rating = 1, content = "다시 써 보니 아쉬워요"),
        )
        snapshots += adminStat(place)
        mockMvc.perform(patch("/admin/reviews/$firstReview/hide").with(asAdmin)).andExpect(status().isOk)
        snapshots += adminStat(place)
        productReviewCommandService.deleteReview(product, secondReview, second)
        snapshots += adminStat(place)
        val public = mockMvc.perform(get(STATS_PATH).param("kind", "FOOD"))

        // then
        assertEquals(
            listOf(null to 0, 5.0 to 1, 4.0 to 2, 3.0 to 2, 1.0 to 1, null to 0),
            snapshots,
        )
        public
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.places[0].reviewCount").value(0))
            .andExpect(jsonPath("$.places[0].rating").doesNotExist())
        assertEquals(
            "4.9/139",
            jdbcTemplate.queryForObject(
                "select trim(trailing '0' from rating::text) || '/' || review_count " +
                    "from archive_guide_places where id = ?",
                String::class.java,
                place,
            ),
        )
    }

    @DisplayName("관리자 장소 집계는 비공개·연결 없는 장소도 후기 없음으로 주고 저장된 평점은 내보내지 않으며 없는 장소는 404 다")
    @Test
    fun adminStatOfUnlinkedPlace() {
        // given
        val hidden = seed.place("hidden", status = "HIDDEN")

        // when
        val found = mockMvc.perform(get("$ADMIN_PATH/$hidden/stats").with(asAdmin))
        val missing = mockMvc.perform(get("$ADMIN_PATH/${hidden + MISSING_OFFSET}/stats").with(asAdmin))

        // then
        found
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.placeId").value(hidden))
            .andExpect(jsonPath("$.reviewCount").value(0))
            .andExpect(jsonPath("$.rating").doesNotExist())
            .andExpect(jsonPath("$.bookedCount").doesNotExist())
        missing
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_NOT_FOUND"))
    }

    @DisplayName("관리자 장소 집계는 로그인 없으면 401, 회원이면 403 이고 GraphQL 도 회원은 FORBIDDEN, 관리자는 같은 값을 받는다")
    @Test
    fun adminStatAuthorization() {
        // given
        val product = seed.product("권한 상품", reviewCount = 2, ratingSum = 7)
        val place = seed.place("auth")
        seed.link(place, product)
        val query = "{ archiveGuidePlaceStat(id: \"$place\") { placeId rating reviewCount } }"

        // when
        val anonymous = mockMvc.perform(get("$ADMIN_PATH/$place/stats"))
        val member = mockMvc.perform(get("$ADMIN_PATH/$place/stats").with(user("2").roles("USER")))
        val graphMember = graphql(query, user("2").roles("USER"))
        val graphAdmin = graphql(query, asAdmin)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(
            "FORBIDDEN",
            graphMember.path("errors").path(0).path("extensions").path("classification").asString(),
        )
        val stat = graphAdmin.path("data").path("archiveGuidePlaceStat")
        assertEquals(3.5, stat.path("rating").asDouble())
        assertEquals(2, stat.path("reviewCount").asInt())
    }

    private fun create(
        product: Long,
        member: Long,
        reservation: Long,
        rating: Int,
    ): Long =
        productReviewCommandService
            .createReview(CreateProductReviewCommand(product, member, reservation, rating, "다녀왔어요 좋았어요"))
            .id

    private fun adminStat(place: Long): Pair<Double?, Int> {
        val body =
            mockMvc
                .perform(get("$ADMIN_PATH/$place/stats").with(asAdmin))
                .andExpect(status().isOk)
                .andReturn()
                .response.contentAsString
        val node = objectMapper.readTree(body)
        val rating = node.path("rating").takeUnless { it.isMissingNode || it.isNull }?.asDouble()
        return rating to node.path("reviewCount").asInt()
    }

    private fun graphql(
        query: String,
        actor: RequestPostProcessor,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val result =
            mockMvc
                .perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content).with(actor))
                .andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    companion object {
        private const val ADMIN_PATH = "/admin/archive/guide-places"
        private const val STATS_PATH = "/api/idolglow/archive/guide-places/stats"
        private const val MISSING_OFFSET = 100_000L
    }
}
