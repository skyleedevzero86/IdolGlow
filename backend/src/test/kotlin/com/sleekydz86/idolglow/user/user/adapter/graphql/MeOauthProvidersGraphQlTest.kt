package com.sleekydz86.idolglow.user.user.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.auth.domain.UserOAuth
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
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
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("내 정보 GraphQL 의 SNS 연결 목록")
class MeOauthProvidersGraphQlTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var userOAuthRepository: UserOAuthRepository

    @DisplayName("연결한 제공자 이름을 주고 연결이 없으면 빈 목록을 준다")
    @Test
    fun returnsLinkedProviders() {
        // given
        val linked = fixture.persistUser().id
        val plain = fixture.persistUser().id
        userOAuthRepository.save(UserOAuth.of(linked, AuthProvider.KAKAO, "k-${UUID.randomUUID()}", "k@test.com"))

        // when
        val linkedMe = me(linked)
        val plainMe = me(plain)

        // then
        assertEquals("[\"KAKAO\"]", linkedMe.path("oauthProviders").toString())
        assertEquals("[]", plainMe.path("oauthProviders").toString())
    }

    private fun me(userId: Long): JsonNode {
        val token = jwtProvider.generateToken(userId, UserRole.USER).accessToken
        val body =
            WebTestClient
                .bindToServer()
                .baseUrl("http://localhost:$port")
                .build()
                .post()
                .uri("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer $token")
                .bodyValue("""{"query":"{ me { oauthProviders } }"}""")
                .exchange()
                .expectBody(String::class.java)
                .returnResult()
                .responseBody
        return ObjectMapper().readTree(body).path("data").path("me")
    }
}
