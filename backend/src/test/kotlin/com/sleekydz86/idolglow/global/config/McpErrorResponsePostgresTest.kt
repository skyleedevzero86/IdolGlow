package com.sleekydz86.idolglow.global.config

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("MCP 오류 응답에 Java 내부 정보가 나가지 않는다")
@TestPropertySource(
    properties = [
        "spring.ai.mcp.server.enabled=true",
        "spring.ai.mcp.server.protocol=STREAMABLE",
        "spring.ai.mcp.server.type=SYNC",
    ],
)
class McpErrorResponsePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
    }

    @DisplayName("없는 세션으로 도구를 부르면 404 와 JSON-RPC 오류만 주고 스택 추적·원인은 주지 않는다")
    @Test
    fun hidesStackTraceWhenSessionUnknown() {
        // given
        val request =
            post("/mcp")
                .with(user("1").roles("ADMIN"))
                .header("mcp-session-id", "unknown-session")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(
                    """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
                        """"params":{"name":"list_reported_contents","arguments":{}}}""",
                )

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.jsonRpcError.code").value(-32603))
            .andExpect(jsonPath("$.jsonRpcError.message").value("Session not found: unknown-session"))
            .andExpect(jsonPath("$.stackTrace").doesNotExist())
            .andExpect(jsonPath("$.cause").doesNotExist())
            .andExpect(jsonPath("$.suppressed").doesNotExist())
    }
}
