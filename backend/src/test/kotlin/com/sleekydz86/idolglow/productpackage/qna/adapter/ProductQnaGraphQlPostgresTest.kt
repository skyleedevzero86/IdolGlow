package com.sleekydz86.idolglow.productpackage.qna.adapter

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode

@DisplayName("상품 Q&A GraphQL 권한·비공개")
class ProductQnaGraphQlPostgresTest : PostgresIntegrationTest() {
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

    @DisplayName("Q-24 로그인 안 한 createProductQna 는 오류이고 질문이 생기지 않으며 회원은 만든다")
    @Test
    fun createRequiresLogin() {
        // given
        val productId = fixture.product()
        val mutation =
            """mutation { createProductQna(productId: $productId, input: {question: "질문"}) { id question } }"""

        // when
        val anonymous = fixture.graphql(mutation, null)
        val member = fixture.graphql(mutation, fixture.member())

        // then
        assertTrue(hasErrors(anonymous))
        assertFalse(hasErrors(member))
        assertEquals("질문", fixture.at(member, "data", "createProductQna", "question").asString())
        assertEquals(1, fixture.qnaCount(productId))
    }

    @DisplayName("Q-24 남의 질문 updateProductQna·deleteProductQna 는 오류이고 본문과 삭제 상태가 그대로다")
    @Test
    fun otherMemberMutationsRejected() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "원래 질문")
        val other = fixture.member()

        // when
        val update =
            fixture.graphql(
                """mutation { updateProductQna(productId: $productId, id: $qnaId, input: {question: "바꿈"}) { id } }""",
                other,
            )
        val delete = fixture.graphql("""mutation { deleteProductQna(productId: $productId, id: $qnaId) }""", other)
        val deleteMutation = """mutation { deleteProductQna(productId: $productId, id: $qnaId) }"""
        val anonymousDelete = fixture.graphql(deleteMutation, null)

        // then
        assertTrue(hasErrors(update))
        assertTrue(hasErrors(delete))
        assertTrue(hasErrors(anonymousDelete))
        assertEquals("원래 질문", fixture.column(qnaId, "question"))
        assertNull(fixture.column(qnaId, "deleted_at"))
    }

    @DisplayName("Q-6 USER·로그인 안 한 answerProductQna·updateProductQnaAnswer 는 오류이고 답변이 바뀌지 않으며 ADMIN 은 단다")
    @Test
    fun answerMutationsForStaffOnly() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "질문")
        val answer = """mutation { answerProductQna(id: $qnaId, answer: "회원 답변") { id } }"""
        val edit = """mutation { updateProductQnaAnswer(id: $qnaId, answer: "회원 고침") { id } }"""

        // when
        val user = fixture.graphql(answer, fixture.member())
        val anonymous = fixture.graphql(answer, null)
        val userPending = fixture.graphql("{ adminPendingProductQnas { totalCount } }", fixture.member())
        val anonymousPending = fixture.graphql("{ adminPendingProductQnas { totalCount } }", null)
        val adminAnswer = """mutation { answerProductQna(id: $qnaId, answer: "직원 답변") { answer } }"""
        val admin = fixture.graphql(adminAnswer, fixture.member(UserRole.ADMIN))
        val userEdit = fixture.graphql(edit, fixture.member())

        // then
        assertTrue(hasErrors(user))
        assertTrue(hasErrors(anonymous))
        assertTrue(hasErrors(userPending))
        assertTrue(hasErrors(anonymousPending))
        assertFalse(hasErrors(admin))
        assertTrue(hasErrors(userEdit))
        assertEquals("직원 답변", fixture.column(qnaId, "answer"))
        assertNull(fixture.column(qnaId, "answer_updated_by"))
    }

    @DisplayName("Q-13 productQnas 조회는 남에게 비공개 본문·답변을 주지 않고 가린 이름만 준다")
    @Test
    fun secretHiddenInQuery() {
        // given
        val productId = fixture.product()
        val author = fixture.member(nickname = "김${java.util.UUID.randomUUID().toString().take(7)}")
        val qnaId = fixture.insertQna(productId, author, "비밀 본문", secret = true)
        fixture.answerDirectly(qnaId, fixture.member(UserRole.ADMIN), "비밀 답변")
        val fields = "totalCount items { question answer secret answered authorName }"
        val query = "{ productQnas(productId: $productId) { $fields } }"

        // when
        val anonymous = fixture.graphql(query, null)
        val mine = fixture.graphql(query, author)

        // then
        val hidden = fixture.at(anonymous, "data", "productQnas", "items", 0)
        assertTrue(hidden.get("question").isNull)
        assertTrue(hidden.get("answer").isNull)
        assertEquals("김**", hidden.get("authorName").asString())
        assertFalse(anonymous.toString().contains("비밀 본문"))
        assertEquals("비밀 본문", fixture.at(mine, "data", "productQnas", "items", 0, "question").asString())
    }

    private fun hasErrors(body: JsonNode): Boolean = body.has("errors") && body.get("errors").size() > 0
}
