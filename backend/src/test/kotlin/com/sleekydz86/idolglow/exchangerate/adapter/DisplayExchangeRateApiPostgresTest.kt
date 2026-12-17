package com.sleekydz86.idolglow.exchangerate.adapter

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.exchangerate.application.DisplayExchangeRateService
import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRate
import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRates
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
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
import java.math.BigDecimal
import java.time.LocalDate

@DisplayName("표시용 환율 조회 API")
class DisplayExchangeRateApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @MockkBean private lateinit var displayExchangeRateService: DisplayExchangeRateService

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("로그인하지 않아도 REST 로 환율과 기준일을 받는다")
    @Test
    fun anonymousReadsRates() {
        // given
        every { displayExchangeRateService.current() } returns rates()

        // when
        val result = mockMvc.perform(get(REST_PATH))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.baseDate").value("2026-12-17"))
            .andExpect(jsonPath("$.rates.length()").value(3))
            .andExpect(jsonPath("$.rates[0].currency").value("USD"))
            .andExpect(jsonPath("$.rates[0].krwPerUnit").value(1400.5))
            .andExpect(jsonPath("$.rates[1].currency").value("JPY"))
            .andExpect(jsonPath("$.rates[1].krwPerUnit").value(9.27))
            .andExpect(jsonPath("$.rates[2].currency").value("CNY"))
    }

    @DisplayName("로그인하지 않아도 GraphQL 로 같은 환율과 기준일을 받는다")
    @Test
    fun anonymousReadsRatesByGraphQl() {
        // given
        every { displayExchangeRateService.current() } returns rates()

        // when
        val result = graphql("{ displayExchangeRates { baseDate rates { currency krwPerUnit } } }")

        // then
        result
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.displayExchangeRates.baseDate").value("2026-12-17"))
            .andExpect(jsonPath("$.data.displayExchangeRates.rates.length()").value(3))
            .andExpect(jsonPath("$.data.displayExchangeRates.rates[0].currency").value("USD"))
            .andExpect(jsonPath("$.data.displayExchangeRates.rates[0].krwPerUnit").value(1400.5))
            .andExpect(jsonPath("$.data.displayExchangeRates.rates[1].krwPerUnit").value(9.27))
    }

    @DisplayName("환율을 받지 못해도 REST 는 200 과 빈 목록을 준다")
    @Test
    fun restReturnsEmptyWhenUnavailable() {
        // given
        every { displayExchangeRateService.current() } returns DisplayExchangeRates.EMPTY

        // when
        val result = mockMvc.perform(get(REST_PATH))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.baseDate").doesNotExist())
            .andExpect(jsonPath("$.rates.length()").value(0))
    }

    @DisplayName("환율을 받지 못해도 GraphQL 은 오류 없이 빈 목록을 준다")
    @Test
    fun graphQlReturnsEmptyWhenUnavailable() {
        // given
        every { displayExchangeRateService.current() } returns DisplayExchangeRates.EMPTY

        // when
        val result = graphql("{ displayExchangeRates { baseDate rates { currency } } }")

        // then
        result
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.displayExchangeRates.baseDate").doesNotExist())
            .andExpect(jsonPath("$.data.displayExchangeRates.rates.length()").value(0))
    }

    @DisplayName("기존 마이페이지 환율 조회는 로그인하지 않으면 계속 막는다")
    @Test
    fun myPageRatesStayClosed() {
        // when
        val result = mockMvc.perform(get("/mypage/exchange-rates/daily"))

        // then
        result.andExpect(status().isUnauthorized)
    }

    @DisplayName("공개 목록 밖의 환율 경로와 쓰기 요청은 로그인하지 않으면 막는다")
    @Test
    fun pathsOutsideAllowlistStayClosed() {
        // when
        val otherPath = mockMvc.perform(get("/api/exchange-rates/other"))
        val postToDisplay = mockMvc.perform(post(REST_PATH))

        // then
        otherPath.andExpect(status().isUnauthorized)
        postToDisplay.andExpect(status().isUnauthorized)
    }

    private fun rates(): DisplayExchangeRates =
        DisplayExchangeRates(
            LocalDate.of(2026, 12, 17),
            listOf(
                DisplayExchangeRate("USD", BigDecimal("1400.5")),
                DisplayExchangeRate("JPY", BigDecimal("9.27")),
                DisplayExchangeRate("CNY", BigDecimal("195.5")),
            ),
        )

    private fun graphql(query: String): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    companion object {
        private const val REST_PATH = "/api/exchange-rates/display"
    }
}
