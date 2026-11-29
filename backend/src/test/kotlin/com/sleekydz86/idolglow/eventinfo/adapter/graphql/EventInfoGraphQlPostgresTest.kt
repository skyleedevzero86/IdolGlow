package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.eventinfo.adapter.FestivalFeed
import com.sleekydz86.idolglow.eventinfo.adapter.web.dto.FestivalEventResponse
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import io.mockk.verify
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

@DisplayName("공연 정보 GraphQL PostgreSQL")
class EventInfoGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @MockkBean private lateinit var festivalFeed: FestivalFeed

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        every { festivalFeed.festivals(any(), any(), any(), any()) } returns
            listOf(item("tour-1", "TOUR_API"), item("kopis-1", "KOPIS"))
    }

    @DisplayName("F7 로그인 없이 GraphQL 로 공연 목록을 받고, 같은 인자의 REST 와 항목·순서가 같다")
    @Test
    fun anonymousMatchesRest() {
        // when
        val graphql =
            graphql("{ eventInfoFestivals(date: \"20261205\", pageNo: 1, numOfRows: 20) { contentId source mapX } }")
        val rest = mockMvc.perform(get("/api/event-info/festivals").param("date", "20261205"))

        // then
        graphql
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.eventInfoFestivals[0].contentId").value("tour-1"))
            .andExpect(jsonPath("$.data.eventInfoFestivals[1].contentId").value("kopis-1"))
            .andExpect(jsonPath("$.data.eventInfoFestivals[1].mapX").value(127.0))
        rest
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].contentId").value("tour-1"))
            .andExpect(jsonPath("$[1].contentId").value("kopis-1"))
        verify(exactly = 2) { festivalFeed.festivals("20261205", 1, 20, any()) }
    }

    @DisplayName("F6 GraphQL 개수 51 은 50 으로 맞추고 REST 는 그대로 넘긴다")
    @Test
    fun graphQlCapsRowsRestDoesNot() {
        // when
        graphql("{ eventInfoFestivals(date: \"20261205\", numOfRows: 51) { contentId } }")
        mockMvc.perform(get("/api/event-info/festivals").param("date", "20261205").param("numOfRows", "51"))

        // then
        verify { festivalFeed.festivals("20261205", 1, 50, any()) }
        verify { festivalFeed.festivals("20261205", 1, 51, any()) }
    }

    private fun graphql(query: String): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun item(
        contentId: String,
        source: String,
    ): FestivalEventResponse =
        FestivalEventResponse(
            contentId = contentId,
            title = "공연",
            address = null,
            eventStartDate = "20261205",
            eventEndDate = "20261205",
            thumbnailImageUrl = null,
            imageUrl = null,
            mapX = 127.0,
            mapY = 37.5,
            phone = null,
            detailUrl = null,
            category = null,
            synopsis = null,
            source = source,
        )
}
