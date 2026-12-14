package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.hamcrest.Matchers.nullValue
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper

@DisplayName("나의 결제 응답의 전표 칸 PostgreSQL")
class MyPaymentSlipFieldsApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    @DisplayName("REST 목록과 상세는 주문번호·결제수단·카드사를 준다")
    fun restReturnsSlipFields() {
        // given
        val owner = fixture.persistUser()
        val payment = createPayment(owner, method = "카드", cardCompany = "신한")

        // when
        val detail = authorized(get("/mypage/payments/${payment.id}"), owner)
        val list = authorized(get("/mypage/payments"), owner)

        // then
        detail
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.orderId").value(payment.orderId))
            .andExpect(jsonPath("$.gatewayMethod").value("카드"))
            .andExpect(jsonPath("$.cardCompany").value("신한"))
        list
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].orderId").value(payment.orderId))
            .andExpect(jsonPath("$[0].gatewayMethod").value("카드"))
            .andExpect(jsonPath("$[0].cardCompany").value("신한"))
    }

    @Test
    @DisplayName("결제수단·카드사가 저장되지 않은 결제는 두 칸이 null 이다")
    fun missingCardInfoIsNull() {
        // given
        val owner = fixture.persistUser()
        val payment = createPayment(owner, method = null, cardCompany = null)

        // when
        val detail = authorized(get("/mypage/payments/${payment.id}"), owner)

        // then
        detail
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.orderId").value(payment.orderId))
            .andExpect(jsonPath("$.gatewayMethod").value(nullValue()))
            .andExpect(jsonPath("$.cardCompany").value(nullValue()))
    }

    @Test
    @DisplayName("GraphQL 상세도 주문번호·결제수단·카드사를 준다")
    fun graphQlReturnsSlipFields() {
        // given
        val owner = fixture.persistUser()
        val payment = createPayment(owner, method = "간편결제", cardCompany = "현대")
        val query = "{ myPaymentDetail(paymentId: \"${payment.id}\") { orderId gatewayMethod cardCompany } }"

        // when
        val result = graphql(query, owner)

        // then
        result
            .andExpect(jsonPath("$.data.myPaymentDetail.orderId").value(payment.orderId))
            .andExpect(jsonPath("$.data.myPaymentDetail.gatewayMethod").value("간편결제"))
            .andExpect(jsonPath("$.data.myPaymentDetail.cardCompany").value("현대"))
    }

    private fun createPayment(
        owner: User,
        method: String?,
        cardCompany: String?,
    ): CreatedPayment {
        val created = fixture.createReservation(owner.id, fixture.persistOpenSlot())
        jdbcTemplate.update(
            "update payments set gateway_method = ?, card_company = ? where id = ?",
            method,
            cardCompany,
            created.payment.paymentId,
        )
        return CreatedPayment(created.payment.paymentId, created.payment.orderId)
    }

    private fun authorized(
        request: MockHttpServletRequestBuilder,
        user: User,
    ): ResultActions = mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun graphql(
        query: String,
        user: User,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private data class CreatedPayment(
        val id: Long,
        val orderId: String,
    )
}
