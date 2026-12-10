package com.sleekydz86.idolglow.productpackage.qna.adapter

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("상품 Q&A REST 권한·비공개·오류")
class ProductQnaApiPostgresTest : PostgresIntegrationTest() {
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

    @DisplayName("Q-1 로그인 안 한 질문은 401 이고 회원 질문은 201 로 앞뒤 공백을 빼고 저장하며 Q-2 없는 상품은 404")
    @Test
    fun askRequiresLogin() {
        // given
        val productId = fixture.product()
        val member = fixture.member()

        // when
        val anonymous = fixture.perform(post(path(productId)), null, mapOf("question" to "질문"))
        val askBody = mapOf("question" to "\u00A0 배송 문의 \n", "secret" to true)
        val created = fixture.perform(post(path(productId)), member, askBody)
        val missing = fixture.perform(post(path(MISSING_PRODUCT)), member, mapOf("question" to "질문"))

        // then
        anonymous.andExpect(status().isUnauthorized)
        created
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.question").value("배송 문의"))
            .andExpect(jsonPath("$.secret").value(true))
            .andExpect(jsonPath("$.mine").value(true))
            .andExpect(jsonPath("$.canEdit").value(true))
        missing.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_PRODUCT_NOT_FOUND"))
        assertEquals(1, fixture.qnaCount(productId))
    }

    @DisplayName("Q-4 501자 질문은 400 이고 저장하지 않는다")
    @Test
    fun tooLongQuestionRejected() {
        // given
        val productId = fixture.product()

        // when
        val result = fixture.perform(post(path(productId)), fixture.member(), mapOf("question" to "가".repeat(501)))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.message").value("질문은 500자 이하여야 합니다. length=501"))
        assertEquals(0, fixture.qnaCount(productId))
    }

    @DisplayName("Q-13 비공개 질문은 남·로그인 안 한 사람에게 본문·답변을 보내지 않고 가린 이름만 주며 작성자·직원은 본다")
    @Test
    fun secretQuestionHiddenFromOthers() {
        // given
        val productId = fixture.product()
        val author = fixture.member(nickname = "홍${UUID.randomUUID().toString().take(8)}")
        val qnaId = fixture.insertQna(productId, author, "비밀 본문", secret = true)
        fixture.answerDirectly(qnaId, fixture.member(UserRole.ADMIN), "비밀 답변")

        // when
        val anonymous = fixture.perform(get(path(productId)), null).andExpect(status().isOk)
        val other = fixture.perform(get(path(productId)), fixture.member()).andExpect(status().isOk)
        val mine = fixture.perform(get(path(productId)), author).andExpect(status().isOk)
        val staff = fixture.perform(get(path(productId)), fixture.member(UserRole.OPERATOR)).andExpect(status().isOk)

        // then
        listOf(anonymous, other).forEach { result ->
            val body = result.andReturn().response.contentAsString
            assertFalse(body.contains("비밀 본문"))
            assertFalse(body.contains("비밀 답변"))
            result
                .andExpect(jsonPath("$.items[0].question").doesNotExist())
                .andExpect(jsonPath("$.items[0].answered").value(true))
                .andExpect(jsonPath("$.items[0].answeredAt").doesNotExist())
                .andExpect(jsonPath("$.items[0].authorName").value("홍**"))
        }
        listOf(mine, staff).forEach { result ->
            result
                .andExpect(jsonPath("$.items[0].question").value("비밀 본문"))
                .andExpect(jsonPath("$.items[0].answer").value("비밀 답변"))
                .andExpect(jsonPath("$.items[0].answeredAt").exists())
                .andExpect(jsonPath("$.items[0].authorName").value(author.nickname.value))
        }
    }

    @DisplayName("Q-11·Q-14 목록은 최신순 10개씩이고 지운 질문은 목록과 총 개수에서 빠진다")
    @Test
    fun listPagesNewestFirst() {
        // given
        val productId = fixture.product()
        val author = fixture.member()
        val ids = (1..12).map { fixture.insertQna(productId, author, "질문 $it") }
        ids.forEachIndexed { index, id -> fixture.stampCreatedAt(id, LIST_BASE_TIME.plusMinutes(index.toLong())) }
        fixture.perform(delete("${path(productId)}/${ids[11]}"), author).andExpect(status().isNoContent)

        // when
        val first = fixture.readJson(fixture.perform(get(path(productId)), null))
        val second = fixture.readJson(fixture.perform(get("${path(productId)}?page=1"), null))

        // then
        assertEquals(11L, first.get("totalCount").asLong())
        assertEquals(10, first.get("items").size())
        assertEquals("질문 11", fixture.at(first, "items", 0, "question").asString())
        assertTrue(first.get("hasNext").asBoolean())
        assertEquals(listOf("질문 1"), fixture.items(second).map { it.get("question").asString() })
        assertFalse(second.get("hasNext").asBoolean())
    }

    @DisplayName("Q-19 남의 질문을 고치거나 지우면 403 PRODUCT_QNA_FORBIDDEN 이고 본문과 삭제 상태가 그대로다")
    @Test
    fun otherMemberForbidden() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "원래 질문")
        val other = fixture.member()

        // when
        val edit = fixture.perform(put("${path(productId)}/$qnaId"), other, mapOf("question" to "바꿈"))
        val remove = fixture.perform(delete("${path(productId)}/$qnaId"), other)

        // then
        edit.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_FORBIDDEN"))
        remove.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_FORBIDDEN"))
        assertEquals("원래 질문", fixture.column(qnaId, "question"))
        assertNull(fixture.column(qnaId, "deleted_at"))
    }

    @DisplayName("Q-18 답변 뒤 작성자가 고치거나 지우면 409 PRODUCT_QNA_ALREADY_ANSWERED 이다")
    @Test
    fun authorBlockedAfterAnswer() {
        // given
        val productId = fixture.product()
        val author = fixture.member()
        val qnaId = fixture.insertQna(productId, author, "원래 질문")
        fixture.answerDirectly(qnaId, fixture.member(UserRole.ADMIN), "답변")

        // when
        val edit = fixture.perform(put("${path(productId)}/$qnaId"), author, mapOf("question" to "바꿈"))
        val remove = fixture.perform(delete("${path(productId)}/$qnaId"), author)

        // then
        edit.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_ALREADY_ANSWERED"))
        remove.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_ALREADY_ANSWERED"))
        assertEquals("원래 질문", fixture.column(qnaId, "question"))
        assertNull(fixture.column(qnaId, "deleted_at"))
    }

    @DisplayName("Q-20 다른 상품 주소로 질문을 고치거나 지우면 404 PRODUCT_QNA_NOT_FOUND 이다")
    @Test
    fun wrongProductPathNotFound() {
        // given
        val author = fixture.member()
        val qnaId = fixture.insertQna(fixture.product(), author, "원래 질문")
        val otherProduct = fixture.product()

        // when
        val result = fixture.perform(put("${path(otherProduct)}/$qnaId"), author, mapOf("question" to "바꿈"))
        val remove = fixture.perform(delete("${path(otherProduct)}/$qnaId"), author)

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_NOT_FOUND"))
        remove.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_NOT_FOUND"))
        assertEquals("원래 질문", fixture.column(qnaId, "question"))
        assertNull(fixture.column(qnaId, "deleted_at"))
    }

    @DisplayName("Q-6 USER 의 답변은 403 이고 Q-9 직원 답변 뒤 다시 답변은 409, Q-9-1 답변 고치기는 200, Q-21 대기 목록에서 빠진다")
    @Test
    fun staffAnswers() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "대기 질문", secret = true)
        val admin = fixture.member(UserRole.ADMIN)
        val operator = fixture.member(UserRole.OPERATOR)
        val pendingBefore = allPendingIds(operator)

        // when
        val user = fixture.perform(post("$ADMIN_PATH/$qnaId/answer"), fixture.member(), mapOf("answer" to "회원 답변"))
        val first = fixture.perform(post("$ADMIN_PATH/$qnaId/answer"), admin, mapOf("answer" to "첫 답변"))
        val second = fixture.perform(post("$ADMIN_PATH/$qnaId/answer"), operator, mapOf("answer" to "두번째"))
        val edited = fixture.perform(put("$ADMIN_PATH/$qnaId/answer"), operator, mapOf("answer" to "고친 답변"))
        val pendingAfter = allPendingIds(admin)

        // then
        user.andExpect(status().isForbidden)
        first.andExpect(status().isOk).andExpect(jsonPath("$.answer").value("첫 답변"))
        second.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_ALREADY_ANSWERED"))
        edited.andExpect(status().isOk).andExpect(jsonPath("$.answer").value("고친 답변"))
        assertTrue(pendingBefore.contains(qnaId))
        assertFalse(pendingAfter.contains(qnaId))
        assertEquals(admin.id.toString(), fixture.column(qnaId, "answered_by"))
        assertEquals(operator.id.toString(), fixture.column(qnaId, "answer_updated_by"))
    }

    @DisplayName("Q-21 USER 는 대기 목록을 못 보고 직원은 상품 이름과 비공개 본문을 함께 본다")
    @Test
    fun pendingListForStaffOnly() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "비공개 대기", secret = true)

        // when
        val user = fixture.perform(get("$ADMIN_PATH/pending"), fixture.member())
        val anonymous = fixture.perform(get("$ADMIN_PATH/pending"), null)
        val staff = allPendingItems(fixture.member(UserRole.OPERATOR))

        // then
        user.andExpect(status().isForbidden)
        anonymous.andExpect(status().isUnauthorized)
        val item = staff.first { it.get("id").asLong() == qnaId }
        assertEquals("비공개 대기", item.get("question").asString())
        assertEquals("Q&A 시험 상품", item.get("productName").asString())
    }

    @DisplayName("Q-19-1 직원은 답변 달린 남의 질문을 지우고 본문 없는 관리자 기록 1줄을 남기며 다시 지우면 404 이다")
    @Test
    fun staffDeletesWithAudit() {
        // given
        val productId = fixture.product()
        val qnaId = fixture.insertQna(productId, fixture.member(), "광고 글")
        val operator = fixture.member(UserRole.OPERATOR)
        fixture.answerDirectly(qnaId, operator, "답변")

        // when
        val result = fixture.perform(delete("${path(productId)}/$qnaId"), operator)
        val again = fixture.perform(delete("${path(productId)}/$qnaId"), operator)
        val list = fixture.readJson(fixture.perform(get(path(productId)), null))

        // then
        result.andExpect(status().isNoContent)
        again.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("PRODUCT_QNA_NOT_FOUND"))
        assertEquals(operator.id.toString(), fixture.column(qnaId, "deleted_by"))
        assertEquals(1, fixture.auditCount(qnaId))
        assertEquals("productId=$productId", fixture.auditDetail(qnaId))
        assertEquals(0L, list.get("totalCount").asLong())
    }

    @DisplayName("H1 탈퇴한 회원의 질문은 상품 문의 목록과 개수에서 빠지고 다른 회원의 질문은 남는다")
    @Test
    fun withdrawnAuthorsQuestionIsHidden() {
        // given
        val productId = fixture.product()
        val author = fixture.member()
        fixture.insertQna(productId, author, "탈퇴 전 질문")
        fixture.insertQna(productId, fixture.member(), "남은 회원 질문")
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", author.id)

        // when
        val result = fixture.perform(get(path(productId)), null)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].question").value("남은 회원 질문"))
            .andExpect(jsonPath("$.totalCount").value(1))
    }

    @DisplayName("H7 H8 정지 회원의 질문은 남고 탈퇴 회원을 사용으로 되돌리면 질문이 다시 나온다")
    @Test
    fun suspendedStaysAndRestoredReturns() {
        // given
        val productId = fixture.product()
        val suspended = fixture.member()
        val restored = fixture.member()
        fixture.insertQna(productId, suspended, "정지 회원 질문")
        fixture.insertQna(productId, restored, "돌아온 회원 질문")
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", suspended.id)
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", restored.id)

        // when
        val hidden = fixture.readJson(fixture.perform(get(path(productId)), null))
        jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", restored.id)
        val shown = fixture.readJson(fixture.perform(get(path(productId)), null))

        // then
        assertEquals(1L, hidden.get("totalCount").asLong())
        assertEquals(listOf("정지 회원 질문"), fixture.items(hidden).map { it.get("question").asString() })
        assertEquals(2L, shown.get("totalCount").asLong())
    }

    @DisplayName("H6 H9 관리자 답변 대기 목록은 탈퇴 회원의 질문을 탈퇴 표시와 함께 그대로 보여 준다")
    @Test
    fun pendingListKeepsWithdrawnAuthorsQuestion() {
        // given
        val productId = fixture.product()
        val author = fixture.member()
        val staff = fixture.member(UserRole.ADMIN)
        val qnaId = fixture.insertQna(productId, author, "탈퇴 전 질문")
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", author.id)

        // when
        val item = allPendingItems(staff).single { it.get("id").asLong() == qnaId }

        // then
        assertEquals(true, item.get("authorWithdrawn").asBoolean())
        assertEquals("탈퇴 전 질문", item.get("question").asString())
    }

    private fun allPendingIds(staff: User): List<Long> = allPendingItems(staff).map { it.get("id").asLong() }

    private fun allPendingItems(staff: User): List<JsonNode> {
        val items = mutableListOf<JsonNode>()
        var page = 0
        do {
            val response = fixture.perform(get("$ADMIN_PATH/pending?page=$page"), staff).andExpect(status().isOk)
            val body = fixture.readJson(response)
            items += fixture.items(body)
            page += 1
        } while (body.get("hasNext").asBoolean())
        return items
    }

    private fun path(productId: Long): String = "/products/$productId/qnas"

    companion object {
        private const val ADMIN_PATH = "/admin/product-qnas"
        private const val MISSING_PRODUCT = 987654321L
        private val LIST_BASE_TIME: LocalDateTime = LocalDateTime.of(2026, 1, 1, 9, 0)
    }
}
