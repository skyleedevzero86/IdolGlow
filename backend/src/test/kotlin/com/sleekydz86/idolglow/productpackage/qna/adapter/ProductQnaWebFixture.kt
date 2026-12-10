package com.sleekydz86.idolglow.productpackage.qna.adapter

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

class ProductQnaWebFixture(
    private val mockMvc: MockMvc,
    private val jwtProvider: JwtProvider,
    private val userJpaRepository: UserJpaRepository,
    private val productJpaRepository: ProductJpaRepository,
    private val jdbcTemplate: JdbcTemplate,
) {
    private val objectMapper = ObjectMapper()

    fun member(
        role: UserRole = UserRole.USER,
        nickname: String? = null,
    ): User {
        val suffix = UUID.randomUUID().toString().take(8)
        val user = User(email = "qna$suffix@test.com", nickname = Nickname.of(nickname ?: "q$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    fun product(): Long = productJpaRepository.saveAndFlush(Product(name = "Q&A 시험 상품", description = "Q&A 시험")).id

    fun perform(
        builder: MockHttpServletRequestBuilder,
        user: User?,
        body: Map<String, Any?>? = null,
    ): ResultActions {
        body?.let { builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(it)) }
        user?.let { builder.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        return mockMvc.perform(builder)
    }

    fun graphql(
        query: String,
        user: User?,
    ): JsonNode {
        val result = perform(post("/graphql"), user, mapOf("query" to query))
        val mvcResult = result.andReturn()
        val finished = if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
        return objectMapper.readTree(finished.andReturn().response.contentAsString)
    }

    fun readJson(result: ResultActions): JsonNode = objectMapper.readTree(result.andReturn().response.contentAsString)

    fun insertQna(
        productId: Long,
        author: User,
        question: String,
        secret: Boolean = false,
    ): Long =
        jdbcTemplate.queryForObject(
            """
            insert into product_qnas (product_id, author_user_id, question, secret, created_at, updated_at)
            values (?, ?, ?, ?, current_timestamp, current_timestamp) returning id
            """.trimIndent(),
            Long::class.java,
            productId,
            author.id,
            question,
            secret,
        )!!

    fun stampCreatedAt(
        qnaId: Long,
        createdAt: LocalDateTime,
    ) {
        jdbcTemplate.update("update product_qnas set created_at = ? where id = ?", createdAt, qnaId)
    }

    fun answerDirectly(
        qnaId: Long,
        staff: User,
        answer: String,
    ) {
        jdbcTemplate.update(
            "update product_qnas set answer = ?, answered_by = ?, answered_at = current_timestamp where id = ?",
            answer,
            staff.id,
            qnaId,
        )
    }

    fun column(
        qnaId: Long,
        name: String,
    ): String? =
        jdbcTemplate.queryForObject("select $name::text from product_qnas where id = ?", String::class.java, qnaId)

    fun auditDetail(qnaId: Long): String? =
        jdbcTemplate.queryForObject(
            "select detail from admin_audit_logs where action_code = 'PRODUCT_QNA_DELETE' and target_id = ?",
            String::class.java,
            qnaId,
        )

    fun auditCount(qnaId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from admin_audit_logs where action_code = 'PRODUCT_QNA_DELETE' and target_id = ?",
            Int::class.java,
            qnaId,
        ) ?: 0

    fun qnaCount(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from product_qnas where product_id = ?",
            Int::class.java,
            productId,
        ) ?: 0

    fun at(
        node: JsonNode,
        vararg keys: Any,
    ): JsonNode =
        keys.fold(node) { current, key ->
            if (key is Int) current.get(key) else current.get(key.toString())
        }

    fun items(page: JsonNode): List<JsonNode> {
        val array = page.get("items")
        return (0 until array.size()).map { array.get(it) }
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
}
