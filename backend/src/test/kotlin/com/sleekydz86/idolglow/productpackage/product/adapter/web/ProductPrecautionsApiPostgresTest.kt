package com.sleekydz86.idolglow.productpackage.product.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID

@DisplayName("상품 주의사항 API PostgreSQL")
class ProductPrecautionsApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    @DisplayName("P-2·P-10·P-11 관리자가 주의사항을 넣어 만들면 앞뒤 공백을 지워 저장하고 로그인 없이 REST·GraphQL 상세에 나온다")
    fun createAndReadPrecautions() {
        // given
        val body = productBody("  촬영 30분 전 도착\n신분증 지참 \n")

        // when
        val created = send(post("/products"), body, user(UserRole.ADMIN))

        // then
        created.andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)
        assertEquals("촬영 30분 전 도착\n신분증 지참", precautions(productId))
        mockMvc
            .perform(get("/products/$productId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.precautions").value("촬영 30분 전 도착\n신분증 지참"))
        graphql("{ product(id: \"$productId\") { precautions } }", null)
            .andExpect(jsonPath("$.data.product.precautions").value("촬영 30분 전 도착\n신분증 지참"))
    }

    @Test
    @DisplayName("P-8·P-10 고치기 요청에서 주의사항을 빼면 지우고 상세는 null 을 돌려준다")
    fun updateWithoutPrecautionsClears() {
        // given
        val admin = user(UserRole.ADMIN)
        val body = productBody("처음 주의사항")
        send(post("/products"), body, admin).andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)

        // when
        val result = send(put("/admin/products/$productId"), body - "precautions", admin)

        // then
        result.andExpect(status().isNoContent)
        assertNull(precautions(productId))
        mockMvc
            .perform(get("/products/$productId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.precautions").value(nullValue()))
        graphql("{ product(id: \"$productId\") { precautions } }", null)
            .andExpect(jsonPath("$.data.product.precautions").value(nullValue()))
    }

    @Test
    @DisplayName("P-3·P-5 2001자 주의사항으로 고치면 400 BAD_REQUEST 이고 이름과 주의사항이 그대로다")
    fun overLengthUpdateIsRejectedWithoutChanges() {
        // given
        val admin = user(UserRole.ADMIN)
        val body = productBody("처음 주의사항")
        send(post("/products"), body, admin).andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)
        val update = body + mapOf("name" to "바뀐 이름", "precautions" to "😀".repeat(2001))

        // when
        val result = send(put("/admin/products/$productId"), update, admin)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("$.message").value("주의사항은 2000자 이하여야 합니다. length=2001"))
        assertEquals(body["name"], name(productId))
        assertEquals("처음 주의사항", precautions(productId))
    }

    @Test
    @DisplayName("P-3 2001자 주의사항으로 만들면 400 BAD_REQUEST 이고 상품이 생기지 않는다")
    fun overLengthCreateIsRejected() {
        // given
        val body = productBody("가".repeat(2001))

        // when
        val result = send(post("/products"), body, user(UserRole.ADMIN))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
        assertEquals(0, countByName(body["name"] as String))
    }

    @Test
    @DisplayName("P-7 일반 회원은 주의사항을 고칠 수 없고 403 이다")
    fun memberCannotUpdate() {
        // given
        val body = productBody("처음 주의사항")
        send(post("/products"), body, user(UserRole.ADMIN)).andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)

        // when
        val result = send(put("/admin/products/$productId"), body + ("precautions" to "바꿈"), user(UserRole.USER))

        // then
        result.andExpect(status().isForbidden)
        assertEquals("처음 주의사항", precautions(productId))
    }

    @Test
    @DisplayName("P-7 GraphQL createProduct 는 주의사항을 받고 비로그인과 일반 회원은 거절한다")
    fun graphQlCreateAcceptsPrecautionsForAdminOnly() {
        // given
        val name = "그래프주의${UUID.randomUUID().toString().take(6)}"
        val day = LocalDate.now().plusDays(3)
        val mutation =
            "mutation { createProduct(input: { name: \"$name\", description: \"설명\", " +
                "slotStartDate: \"$day\", slotEndDate: \"$day\", precautions: \" 우천 시 취소 \" }) { id } }"

        // when
        val anonymous = graphql(mutation, null)
        val member = graphql(mutation, user(UserRole.USER))
        val admin = graphql(mutation, user(UserRole.ADMIN))

        // then
        anonymous
            .andExpect(jsonPath("$.data.createProduct").doesNotExist())
            .andExpect(jsonPath("$.errors[0].extensions.classification").value("UNAUTHORIZED"))
        member
            .andExpect(jsonPath("$.data.createProduct").doesNotExist())
            .andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"))
        admin.andExpect(jsonPath("$.data.createProduct.id").exists())
        assertEquals(1, countByName(name))
        assertEquals("우천 시 취소", precautions(productIdByName(name)))
    }

    private fun productBody(precautions: String?): Map<String, Any?> =
        mapOf(
            "name" to "주의사항${UUID.randomUUID().toString().take(8)}",
            "description" to "설명",
            "basePrice" to 10000,
            "slotStartDate" to LocalDate.now().plusDays(3).toString(),
            "slotEndDate" to LocalDate.now().plusDays(3).toString(),
            "slotStartHour" to 9,
            "slotEndHour" to 10,
            "slotStartTime" to "09:00",
            "slotEndTime" to "10:00",
            "optionIds" to emptyList<Long>(),
            "tagNames" to emptyList<String>(),
            "tourAttractionPicks" to emptyList<Any>(),
            "precautions" to precautions,
        )

    private fun send(
        request: MockHttpServletRequestBuilder,
        body: Map<String, Any?>,
        user: User,
    ): ResultActions =
        mockMvc.perform(
            request
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)),
        )

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun productIdByName(name: String): Long =
        jdbcTemplate.queryForObject("select id from products where name = ?", Long::class.java, name)!!

    private fun countByName(name: String): Int =
        jdbcTemplate.queryForObject("select count(*) from products where name = ?", Int::class.java, name)!!

    private fun precautions(productId: Long): String? =
        jdbcTemplate.queryForObject("select precautions from products where id = ?", String::class.java, productId)

    private fun name(productId: Long): String? =
        jdbcTemplate.queryForObject("select name from products where id = ?", String::class.java, productId)

    private fun user(role: UserRole): User {
        val suffix = UUID.randomUUID().toString().take(8)
        val user = User(email = "pc$suffix@test.com", nickname = Nickname.of("p$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
}
