package com.sleekydz86.idolglow.architecture

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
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
@DisplayName("GraphQL 뮤테이션")
class GraphQlMutationBehaviorTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @Autowired
    private lateinit var userRepository: UserRepository

    private lateinit var webTestClient: WebTestClient

    @BeforeEach
    fun setUp() {
        webTestClient =
            WebTestClient
                .bindToServer()
                .baseUrl("http://localhost:$port")
                .build()
    }

    @DisplayName("인증 없이 toggleWish 호출시 오류를 반환한다")
    @Test
    fun toggleWishWithoutAuthReturnsError() {
        // given
        val query =
            """
            {
              "query": "mutation { toggleWish(productId: \"1\") { wished } }"
            }
            """.trimIndent()

        // when / then
        webTestClient
            .post()
            .uri("/graphql")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(query)
            .exchange()
            .expectStatus()
            .isOk
            .expectBody()
            .jsonPath("$.errors")
            .exists()
    }

    @DisplayName("W5 인증 없이 withdrawAccount 를 부르면 UNAUTHORIZED 분류 오류이고 결과 값을 주지 않는다")
    @Test
    fun withdrawAccountWithoutAuthReturnsError() {
        // given
        val query = """{"query": "mutation { withdrawAccount }"}"""

        // when
        val body =
            webTestClient
                .post()
                .uri("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(query)
                .exchange()
                .expectBody()

        // then
        body
            .jsonPath("$.errors[0].extensions.classification")
            .isEqualTo("UNAUTHORIZED")
            .jsonPath("$.data.withdrawAccount")
            .doesNotExist()
    }

    @DisplayName("W2 로그인한 회원이 withdrawAccount 를 부르면 true 이고 그 회원만 WITHDRAWN 이 된다")
    @Test
    fun withdrawAccountChangesOnlyTheCaller() {
        // given
        val suffix = System.nanoTime().toString().takeLast(SUFFIX_LENGTH)
        val caller = userRepository.save(User(email = "gq$suffix@test.com", nickname = Nickname.of("gq$suffix")))
        val other = userRepository.save(User(email = "go$suffix@test.com", nickname = Nickname.of("go$suffix")))
        val token = jwtProvider.generateToken(userId = caller.id, role = UserRole.USER)

        // when
        webTestClient
            .post()
            .uri("/graphql")
            .header(HttpHeaders.AUTHORIZATION, "Bearer ${token.accessToken}")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("""{"query": "mutation { withdrawAccount }"}""")
            .exchange()
            .expectStatus()
            .isOk
            .expectBody()
            .jsonPath("$.data.withdrawAccount")
            .isEqualTo(true)

        // then
        assertEquals(UserAccountStatus.WITHDRAWN, userRepository.findById(caller.id)?.accountStatus)
        assertEquals(UserAccountStatus.APPROVED, userRepository.findById(other.id)?.accountStatus)
    }

    @DisplayName("인증된 toggleWish 호출은 존재하지 않는 상품이면 오류를 반환한다")
    @Test
    fun toggleWishForMissingProductReturnsError() {
        // given
        val token = jwtProvider.generateToken(userId = 999_999L, role = UserRole.USER)
        val query =
            """
            {
              "query": "mutation { toggleWish(productId: \"999999\") { wished } }"
            }
            """.trimIndent()

        // when / then
        webTestClient
            .post()
            .uri("/graphql")
            .header(HttpHeaders.AUTHORIZATION, "Bearer ${token.accessToken}")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(query)
            .exchange()
            .expectStatus()
            .isOk
            .expectBody()
            .jsonPath("$.errors")
            .exists()
    }

    companion object {
        private const val SUFFIX_LENGTH = 6
    }
}
