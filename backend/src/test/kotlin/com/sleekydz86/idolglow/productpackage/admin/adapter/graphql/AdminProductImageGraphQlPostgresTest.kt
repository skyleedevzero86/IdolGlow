package com.sleekydz86.idolglow.productpackage.admin.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.application.ProductImageCommandService
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageUpload
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@DisplayName("관리자 상품 이미지 GraphQL PostgreSQL")
class AdminProductImageGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var commandService: ProductImageCommandService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("R24 비로그인·회원이 조회·지우기를 부르면 오류이고 이미지가 그대로다")
    @Test
    fun nonAdminRejected() {
        // given
        val productId = productWithImages(1)
        val imageId = firstImageId(productId)
        val delete = "mutation { deleteAdminProductImage(productId: \"$productId\", imageId: \"$imageId\") { id } }"
        val query = "{ adminProductImages(productId: \"$productId\") { id } }"

        // when
        val anonymousDelete = graphql(delete, null)
        val memberDelete = graphql(delete, user(UserRole.USER))
        val memberQuery = graphql(query, user(UserRole.USER))

        // then
        anonymousDelete
            .andExpect(jsonPath("$.errors").exists())
            .andExpect(jsonPath("$.data.deleteAdminProductImage").doesNotExist())
        memberDelete
            .andExpect(jsonPath("$.errors").exists())
            .andExpect(jsonPath("$.data.deleteAdminProductImage").doesNotExist())
        memberQuery
            .andExpect(jsonPath("$.errors").exists())
            .andExpect(jsonPath("$.data.adminProductImages").doesNotExist())
        assertEquals(1, rows(productId))
    }

    @DisplayName("결정 7 관리자 조회는 REST 와 같고, 지우기는 남은 이미지를 준다")
    @Test
    fun adminResultsMatchRest() {
        // given
        val productId = productWithImages(2)
        val admin = user(UserRole.ADMIN)
        val first = firstImageId(productId)

        // when
        val graph =
            graphql("{ adminProductImages(productId: \"$productId\") { id sortOrder originalFilename } }", admin)
        val rest =
            mockMvc.perform(get("/admin/products/$productId/images").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        val deleted =
            graphql(
                "mutation { deleteAdminProductImage(productId: \"$productId\", imageId: \"$first\") { id sortOrder } }",
                admin,
            )

        // then
        graph
            .andExpect(jsonPath("$.data.adminProductImages.length()").value(2))
            .andExpect(jsonPath("$.data.adminProductImages[0].id").value(first.toString()))
        rest.andExpect(jsonPath("$[0].id").value(first))
        deleted
            .andExpect(jsonPath("$.data.deleteAdminProductImage.length()").value(1))
            .andExpect(jsonPath("$.data.deleteAdminProductImage[0].sortOrder").value(0))
        assertEquals(1, rows(productId))
    }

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

    private fun productWithImages(count: Int): Long {
        val productId =
            productCommandRepository
                .save(
                    Product.createWithTimeSlots(
                        name = "그래프${UUID.randomUUID().toString().take(6)}",
                        description = "설명",
                        basePrice = BigDecimal("10000"),
                        options = emptyList(),
                        tagNames = emptyList(),
                        slotStartDate = LocalDate.now().plusDays(3),
                        slotEndDate = LocalDate.now().plusDays(3),
                        slotEndTime = LocalTime.of(11, 0),
                    ),
                ).id
        commandService.upload(productId, (1..count).map { ProductImageUpload(png(), "g$it.png") })
        return productId
    }

    private fun png(): ByteArray =
        ByteArray(SIZE).also { bytes ->
            intArrayOf(0x89, 0x50, 0x4E, 0x47).forEachIndexed { index, value -> bytes[index] = value.toByte() }
        }

    private fun firstImageId(productId: Long): Long =
        jdbcTemplate.queryForObject(
            "select id from images where aggregate_type = 'PRODUCT' and aggregate_id = ? and sort_order = 0",
            Long::class.java,
            productId,
        )!!

    private fun rows(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from images where aggregate_type = 'PRODUCT' and aggregate_id = ?",
            Int::class.java,
            productId,
        )!!

    private fun user(role: UserRole): User {
        val raw = UUID.randomUUID().toString()
        val suffix = raw.replace("-", "").take(8)
        val user = User(email = "gi$suffix@test.com", nickname = Nickname.of("g$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private companion object {
        const val SIZE = 32
    }
}
