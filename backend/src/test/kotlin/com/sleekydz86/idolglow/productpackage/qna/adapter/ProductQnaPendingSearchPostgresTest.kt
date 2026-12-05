package com.sleekydz86.idolglow.productpackage.qna.adapter

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import java.util.UUID

@DisplayName("상품 Q&A 답변 대기 검색")
class ProductQnaPendingSearchPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var fixture: ProductQnaWebFixture

    @BeforeEach
    fun setUp() {
        val mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = ProductQnaWebFixture(mockMvc, jwtProvider, userJpaRepository, productJpaRepository, jdbcTemplate)
    }

    @DisplayName("Q11 검색어는 질문 글을 영문 대소문자 없이 찾고 %와 _ 는 글자 그대로 찾으며 Q13 총 건수는 거른 결과로 센다")
    @Test
    fun questionKeywordMatchesLiterally() {
        // given
        val token = token()
        val productId = fixture.product()
        val hit = fixture.insertQna(productId, fixture.member(), "${token.uppercase()} 50%_할인 되나요")
        fixture.insertQna(productId, fixture.member(), "${token.uppercase()} 50xx할인 되나요")
        val answered = fixture.insertQna(productId, fixture.member(), "$token 50%_할인 답변됨")
        fixture.answerDirectly(answered, fixture.member(UserRole.ADMIN), "답변")

        // when
        val body = pending("${mixedCase(token)} 50%_", fixture.member(UserRole.OPERATOR))

        // then
        assertEquals(1, body.get("totalCount").asInt())
        assertEquals(listOf(hit), ids(body))
        assertFalse(body.get("hasNext").asBoolean())
    }

    @DisplayName("Q11 검색어는 상품 이름과 작성자 닉네임에서도 찾는다")
    @Test
    fun productNameAndNicknameMatch() {
        // given
        val token = token()
        val namedProduct = productJpaRepository.saveAndFlush(Product(name = "검색상품 $token", description = "검색")).id
        val byProduct = fixture.insertQna(namedProduct, fixture.member(), "상품 이름으로 찾기")
        val author = fixture.member(nickname = "닉${token.uppercase()}")
        val byNickname = fixture.insertQna(fixture.product(), author, "닉네임으로 찾기")
        val staff = fixture.member(UserRole.ADMIN)

        // when
        val productBody = pending("검색상품 $token", staff)
        val nicknameBody = pending("닉${mixedCase(token)}", staff)

        // then
        assertEquals(listOf(byProduct), ids(productBody))
        assertEquals(listOf(byNickname), ids(nicknameBody))
    }

    @DisplayName("Q12 공백뿐인 검색어는 거르지 않고 50자 이모지는 통과하며 51자는 400 BAD_REQUEST 이다")
    @Test
    fun keywordLengthBoundary() {
        // given
        val staff = fixture.member(UserRole.ADMIN)
        fixture.insertQna(fixture.product(), fixture.member(), "길이 경계 질문")
        val all = fixture.readJson(fixture.perform(get(PENDING), staff)).get("totalCount").asLong()

        // when
        val blank = fixture.perform(get(PENDING).param("keyword", "   "), staff)
        val fifty = fixture.perform(get(PENDING).param("keyword", "😀".repeat(50)), staff)
        val fiftyOne = fixture.perform(get(PENDING).param("keyword", "😀".repeat(51)), staff)

        // then
        blank.andExpect(status().isOk).andExpect(jsonPath("$.totalCount").value(all))
        fifty.andExpect(status().isOk).andExpect(jsonPath("$.totalCount").value(0))
        fiftyOne.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
    }

    @DisplayName("Q13 GraphQL keyword 는 REST 와 같은 결과이고 USER 는 오류이며 51자는 BAD_REQUEST 이다")
    @Test
    fun graphqlKeywordMatchesRest() {
        // given
        val token = token()
        val qnaId = fixture.insertQna(fixture.product(), fixture.member(), "그래프 $token 질문")
        val query = """{ adminPendingProductQnas(keyword: "$token") { totalCount items { id } } }"""
        val tooLong = """{ adminPendingProductQnas(keyword: "${"가".repeat(51)}") { totalCount } }"""
        val admin = fixture.member(UserRole.ADMIN)

        // when
        val staffBody = fixture.graphql(query, admin)
        val userBody = fixture.graphql(query, fixture.member())
        val tooLongBody = fixture.graphql(tooLong, admin)
        val rest = pending(token, admin)

        // then
        val result = staffBody.get("data").get("adminPendingProductQnas")
        assertEquals(1, result.get("totalCount").asInt())
        val firstId =
            result
                .get("items")
                .get(0)
                .get("id")
                .asLong()
        assertEquals(qnaId, firstId)
        assertEquals(ids(rest), listOf(qnaId))
        assertTrue(userBody.has("errors"))
        val error = tooLongBody.get("errors").get(0).get("extensions")
        assertEquals("BAD_REQUEST", error.get("errorCode").asString())
    }

    private fun pending(
        keyword: String,
        staff: User,
    ): JsonNode {
        val response: ResultActions =
            fixture.perform(get(PENDING).param("keyword", keyword), staff).andExpect(status().isOk)
        return fixture.readJson(response)
    }

    private fun ids(body: JsonNode): List<Long> = fixture.items(body).map { it.get("id").asLong() }

    private fun token(): String {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(6)
        return "qz$suffix"
    }

    private fun mixedCase(token: String): String = token.first().uppercase() + token.drop(1)

    companion object {
        private const val PENDING = "/admin/product-qnas/pending"
    }
}
