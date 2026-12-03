package com.sleekydz86.idolglow.productpackage.product.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID

@DisplayName("상품 판매 기간 API PostgreSQL")
class ProductSalePeriodApiPostgresTest : PostgresIntegrationTest() {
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
    @DisplayName("S1 관리자가 판매 기간을 넣어 등록하면 저장되고 상세 REST·GraphQL 에 두 시각과 판매 상태가 나온다")
    fun createWithSalePeriodAndRead() {
        // given
        val admin = user(UserRole.ADMIN)
        val body = productBody("2026-11-01T09:00", "2099-12-01T01:00")

        // when
        val created = create(body, admin)

        // then
        created.andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)
        assertThat(saleColumns(productId)).isEqualTo("2026-11-01T09:00|2099-12-01T01:00")
        mockMvc
            .perform(get("/products/$productId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.saleStartsAt").value("2026-11-01T09:00:00"))
            .andExpect(jsonPath("$.saleEndsAt").value("2099-12-01T01:00:00"))
            .andExpect(jsonPath("$.saleStatus").value("ON_SALE"))
        graphql("{ product(id: \"$productId\") { saleStartsAt saleEndsAt saleStatus } }", null)
            .andExpect(jsonPath("$.data.product.saleStartsAt").value("2026-11-01T09:00"))
            .andExpect(jsonPath("$.data.product.saleStatus").value("ON_SALE"))
    }

    @Test
    @DisplayName("S8 판매가 끝난 상품 상세는 SALE_ENDED 를 돌려준다")
    fun endedProductShowsSaleEnded() {
        // given
        val admin = user(UserRole.ADMIN)
        val body = productBody("2026-01-01T00:00", "2026-01-02T00:00")
        create(body, admin).andExpect(status().isCreated)
        val productId = productIdByName(body["name"] as String)

        // when
        val result = mockMvc.perform(get("/products/$productId"))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.saleStatus").value("SALE_ENDED"))
    }

    @ParameterizedTest(name = "시작={0} 종료={1}")
    @CsvSource(
        "2026-11-01T09:00, ",
        ", 2026-12-01T01:00",
        "2026-11-01T09:00, 2026-11-01T09:00",
        "2026-11-01T09:00, 2026-11-01T08:00",
        "2026-11-01T09:00:30, 2026-12-01T01:00",
    )
    @DisplayName("S1·S2 판매 기간 입력이 규칙을 어기면 400 이고 상품이 생기지 않는다")
    fun invalidPeriodIsRejected(
        start: String?,
        end: String?,
    ) {
        // given
        val admin = user(UserRole.ADMIN)
        val body = productBody(start, end)

        // when
        val result = create(body, admin)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value(startsWith("판매")))
        assertThat(countByName(body["name"] as String)).isZero()
    }

    @Test
    @DisplayName("GraphQL createProduct 는 판매 기간을 받고, 비로그인과 일반 회원은 거절한다")
    fun graphQlCreateProductAcceptsPeriodAndRequiresAdmin() {
        // given
        val name = "그래프판매${UUID.randomUUID().toString().take(6)}"
        val mutation =
            "mutation { createProduct(input: { name: \"$name\", description: \"설명\", " +
                "slotStartDate: \"${LocalDate.now().plusDays(3)}\", slotEndDate: \"${LocalDate.now().plusDays(3)}\", " +
                "saleStartsAt: \"2026-11-01T09:00\", saleEndsAt: \"2099-12-01T01:00\" }) { id } }"

        // when
        val anonymous = graphql(mutation, null)
        val member = graphql(mutation, user(UserRole.USER))
        val admin = graphql(mutation, user(UserRole.ADMIN))

        // then
        anonymous.andExpect(jsonPath("$.data.createProduct").doesNotExist())
        member.andExpect(jsonPath("$.data.createProduct").doesNotExist())
        admin.andExpect(jsonPath("$.data.createProduct.id").exists())
        assertThat(countByName(name)).isEqualTo(1)
        assertThat(saleColumns(productIdByName(name))).isEqualTo("2026-11-01T09:00|2099-12-01T01:00")
    }

    private fun productBody(
        start: String?,
        end: String?,
    ): Map<String, Any?> =
        mapOf(
            "name" to "판매기간${UUID.randomUUID().toString().take(8)}",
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
            "saleStartsAt" to start?.trim()?.ifEmpty { null },
            "saleEndsAt" to end?.trim()?.ifEmpty { null },
        )

    private fun create(
        body: Map<String, Any?>,
        user: User,
    ): ResultActions =
        mockMvc.perform(
            post("/products")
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

    private fun saleColumns(productId: Long): String =
        jdbcTemplate.queryForObject(
            "select to_char(sale_starts_at, 'YYYY-MM-DD\"T\"HH24:MI') || '|' || " +
                "to_char(sale_ends_at, 'YYYY-MM-DD\"T\"HH24:MI') from products where id = ?",
            String::class.java,
            productId,
        )!!

    private fun user(role: UserRole): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "sp$suffix@test.com", nickname = Nickname.of("s$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
}
