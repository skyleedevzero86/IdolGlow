package com.sleekydz86.idolglow.admin.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.reactive.server.WebTestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("관리자 대시보드 GraphQL")
class AdminDashboardGraphQlTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @Autowired
    private lateinit var fixture: PostgresReservationFixture

    private val objectMapper = ObjectMapper()
    private lateinit var webTestClient: WebTestClient

    @BeforeEach
    fun setUp() {
        webTestClient = WebTestClient.bindToServer().baseUrl("http://localhost:$port").build()
    }

    @DisplayName("비로그인과 일반 회원은 오류이고 데이터를 주지 않는다")
    @Test
    fun adminOnly() {
        // given
        val query = "{ adminDashboard { summary { members { total } } } }"

        // when
        val anonymous = graphql(query, null)
        val member = graphql(query, token(UserRole.USER))

        // then
        assertThat(anonymous.path("errors").isEmpty).isFalse()
        val anonymousData = anonymous.path("data")
        assertThat(anonymousData.path("adminDashboard").isMissingNode || anonymousData.isNull).isTrue()
        assertThat(member.path("errors").isEmpty).isFalse()
    }

    @DisplayName("관리자는 한 번 요청으로 여덟 조각을 받고 회원·매출 요약은 REST 와 같다")
    @Test
    fun oneRequestMatchesRest() {
        // given
        val admin = token(UserRole.ADMIN)
        val query =
            "{ adminDashboard { summary { members { total joinedToday } " +
                "revenue { expectedMonthlyAmount activeBillingCount } " +
                "visitors { today daily { date } } } serverMetrics { hours points { overallStatus } } " +
                "paymentOverview { totalCount } paymentCharts { byStatus { status count } } " +
                "subscriptions { totalSubscribers activeScheduleCount } recentMembers { userId } " +
                "surveyForms { id title } reportedPosts { postId } } }"

        // when
        val result = graphql(query, admin)
        val rest = rest("/admin/dashboard/summary", admin)

        // then
        val dashboard = result.path("data").path("adminDashboard")
        assertThat(result.path("errors").isMissingNode).isTrue()
        assertThat(
            dashboard
                .path("summary")
                .path("members")
                .path("total")
                .asInt(),
        ).isEqualTo(rest.path("members").path("total").asInt())
        assertThat(
            dashboard
                .path("summary")
                .path("revenue")
                .path("expectedMonthlyAmount")
                .asText(),
        ).isEqualTo(
            rest
                .path("revenue")
                .path("expectedMonthlyAmount")
                .asLong()
                .toString(),
        )
        assertThat(dashboard.path("serverMetrics").path("hours").asInt()).isEqualTo(24)
        assertThat(dashboard.path("surveyForms").size()).isLessThanOrEqualTo(3)
    }

    @DisplayName("신규 회원 limit 100 은 20 명까지, 서버 상태 hours 500 은 168 시간으로 자른다")
    @Test
    fun argumentLimits() {
        // given
        repeat(21) { fixture.persistUser() }
        val query = "{ adminDashboard { recentMembers(limit: 100) { userId } serverMetrics(hours: 500) { hours } } }"

        // when
        val result = graphql(query, token(UserRole.ADMIN))

        // then
        val dashboard = result.path("data").path("adminDashboard")
        assertThat(dashboard.path("recentMembers").size()).isEqualTo(20)
        assertThat(dashboard.path("serverMetrics").path("hours").asInt()).isEqualTo(168)
    }

    private fun token(role: UserRole): String = jwtProvider.generateToken(fixture.persistUser().id, role).accessToken

    private fun graphql(
        query: String,
        bearer: String?,
    ): JsonNode {
        val request = webTestClient.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON)
        val withAuth = bearer?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") } ?: request
        val body =
            withAuth
                .bodyValue(objectMapper.writeValueAsString(mapOf("query" to query)))
                .exchange()
                .expectBody(String::class.java)
                .returnResult()
                .responseBody
        return objectMapper.readTree(body)
    }

    private fun rest(
        path: String,
        bearer: String,
    ): JsonNode {
        val body =
            webTestClient
                .get()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer $bearer")
                .exchange()
                .expectBody(String::class.java)
                .returnResult()
                .responseBody
        return objectMapper.readTree(body)
    }
}
