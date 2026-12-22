package com.sleekydz86.idolglow.ops.adapter.web

import com.sleekydz86.idolglow.ops.application.OpsIncidentPostgresSupport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("운영 장애 기록 조회 권한과 응답")
class AdminOpsIncidentApiPostgresTest : OpsIncidentPostgresSupport() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("REST 목록은 비로그인 401, 회원 403, 운영자·승인자·관리자 200")
    @Test
    fun restAuthorization() {
        // given
        incident()

        // when
        val anonymous = mockMvc.perform(get(LIST))
        val member = mockMvc.perform(get(LIST).with(user("1").roles("USER")))
        val allowed =
            listOf("OPERATOR", "APPROVER", "ADMIN").map { mockMvc.perform(get(LIST).with(user("1").roles(it))) }

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        allowed.forEach { it.andExpect(status().isOk).andExpect(jsonPath("$[0].status").exists()) }
    }

    @DisplayName("상세는 수집 근거와 AI 분석을 다른 칸으로 주고 실패 건 본문은 주지 않는다")
    @Test
    fun detailSeparatesEvidenceAndAi() {
        // given
        val (incidentId, _) = proposedIncident(deadLetter())

        // when
        val body =
            mockMvc
                .perform(get("$LIST/$incidentId").with(user("1").roles("OPERATOR")))
                .andExpect(status().isOk)
                .andReturn()
                .response.contentAsString

        // then
        val detail = objectMapper.readTree(body)
        assertTrue(detail.path("evidenceJson").asString().contains("search.engine.ready"))
        assertEquals("검색 엔진 연결 실패로 색인 반영이 멈춤", detail.path("aiCause").asString())
        assertEquals("fake-llm", detail.path("aiProvider").asString())
        assertEquals("REQUESTED", detail.path("summary").path("changeRequestStatus").asString())
        assertTrue(!body.contains("payload-must-not-leak"))
    }

    @DisplayName("GraphQL 조회는 비로그인 UNAUTHORIZED, 회원 FORBIDDEN, 운영자는 데이터")
    @Test
    fun graphQlAuthorization() {
        // given
        incident()
        val query = "{ opsIncidents { id status alertName } }"

        // when
        val anonymous = graphql(query, null)
        val member = graphql(query, "USER")
        val operator = graphql(query, "OPERATOR")

        // then
        assertEquals("UNAUTHORIZED", anonymous.at("/errors/0/extensions/classification").asString())
        assertEquals("FORBIDDEN", member.at("/errors/0/extensions/classification").asString())
        assertTrue(operator.at("/data/opsIncidents").size() >= 1)
    }

    @DisplayName("웹훅 경로는 로그인 없이 닿지만 비밀값이 없으면 401 이고 장애 기록을 만들지 않는다")
    @Test
    fun webhookIsPublicButAuthenticated() {
        // given
        val before = count("select count(*) from ops_incident")

        // when
        val request = post("/api/ops/alerts/grafana").contentType(MediaType.APPLICATION_JSON).content("{}")
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isUnauthorized)
        assertEquals(before, count("select count(*) from ops_incident"))
    }

    private fun graphql(
        query: String,
        role: String?,
    ): JsonNode {
        val request: MockHttpServletRequestBuilder =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        role?.let { request.with(user("1").roles(it)) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    companion object {
        private const val LIST = "/admin/ops-incidents"
    }
}
