package com.sleekydz86.idolglow.mypage.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.notification.application.NotificationCommandService
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("회원 대시보드 GraphQL")
class MyDashboardGraphQlTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @Autowired
    private lateinit var fixture: PostgresReservationFixture

    @Autowired
    private lateinit var notificationCommandService: NotificationCommandService

    private lateinit var webTestClient: WebTestClient

    @BeforeEach
    fun setUp() {
        webTestClient = WebTestClient.bindToServer().baseUrl("http://localhost:$port").build()
    }

    @DisplayName("로그인하지 않으면 오류이고 데이터를 주지 않는다")
    @Test
    fun anonymousRejected() {
        // when
        val result = post("{ myDashboard { unreadNotificationCount } }", null)

        // then
        result
            .expectStatus()
            .isOk
            .expectBody()
            .jsonPath("$.errors")
            .exists()
            .jsonPath("$.data")
            .doesNotExist()
    }

    @DisplayName("한 번 요청으로 본인 알림 수·최근 알림·집계·결제·구독을 받고 다른 회원 알림은 섞이지 않는다")
    @Test
    fun oneRequestReturnsOwnSummary() {
        // given
        val me = fixture.persistUser()
        val other = fixture.persistUser()
        repeat(4) { index -> notify(me.id, "내 알림 $index") }
        notify(other.id, "다른 회원 알림")
        val bearer = jwtProvider.generateToken(me.id, UserRole.USER).accessToken
        val query =
            "{ myDashboard { unreadNotificationCount reportCount visitDays postCount reviewCount " +
                "subscription { status } payments { paymentId } recentNotifications { title } } }"

        // when
        val result = post(query, bearer)

        // then
        result
            .expectBody()
            .jsonPath("$.errors")
            .doesNotExist()
            .jsonPath("$.data.myDashboard.unreadNotificationCount")
            .isEqualTo(4)
            .jsonPath("$.data.myDashboard.recentNotifications.length()")
            .isEqualTo(3)
            .jsonPath("$.data.myDashboard.recentNotifications[?(@.title == '다른 회원 알림')]")
            .isEmpty()
            .jsonPath("$.data.myDashboard.reportCount")
            .isEqualTo(0)
            .jsonPath("$.data.myDashboard.postCount")
            .isEqualTo(0)
            .jsonPath("$.data.myDashboard.payments.length()")
            .isEqualTo(0)
            .jsonPath("$.data.myDashboard.subscription")
            .doesNotExist()
    }

    @DisplayName("최근 알림 개수는 요청한 size 를 따르고 최대 20개로 자른다")
    @Test
    fun notificationSizeLimit() {
        // given
        val me = fixture.persistUser()
        repeat(22) { index -> notify(me.id, "알림 $index") }
        val bearer = jwtProvider.generateToken(me.id, UserRole.USER).accessToken

        // when
        val five = post("{ myDashboard { recentNotifications(size: 5) { id } } }", bearer)
        val many = post("{ myDashboard { recentNotifications(size: 100) { id } } }", bearer)

        // then
        five.expectBody().jsonPath("$.data.myDashboard.recentNotifications.length()").isEqualTo(5)
        many.expectBody().jsonPath("$.data.myDashboard.recentNotifications.length()").isEqualTo(20)
    }

    private fun notify(
        userId: Long,
        title: String,
    ) {
        notificationCommandService.create(userId, NotificationType.RESERVATION_CONFIRMED, title, "본문")
    }

    private fun post(
        query: String,
        bearer: String?,
    ): WebTestClient.ResponseSpec {
        val request = webTestClient.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON)
        val withAuth = bearer?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") } ?: request
        return withAuth.bodyValue("""{"query":"$query"}""").exchange()
    }
}
