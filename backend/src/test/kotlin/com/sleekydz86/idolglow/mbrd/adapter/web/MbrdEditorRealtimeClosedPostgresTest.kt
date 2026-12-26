package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("문서 실시간 편집 연결 차단")
class MbrdEditorRealtimeClosedPostgresTest : PostgresIntegrationTest() {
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

    @Test
    @DisplayName("로그인하지 않으면 실시간 편집의 연결·전송 요청이 401 로 막힌다")
    fun rejectsAnonymous() {
        // given
        val requests = realtimeRequests()

        // when
        val statuses = requests.map { mockMvc.perform(it) }

        // then
        statuses.forEach { it.andExpect(status().isUnauthorized) }
    }

    @Test
    @DisplayName("로그인한 회원은 실시간 편집의 연결·전송 요청이 403 으로 막힌다")
    fun rejectsMember() {
        // given
        val requests = realtimeRequests().map { it.with(user("1").roles("USER")) }

        // when
        val statuses = requests.map { mockMvc.perform(it) }

        // then
        statuses.forEach { it.andExpect(status().isForbidden) }
    }

    @Test
    @DisplayName("관리자도 실시간 편집의 연결·전송 요청이 403 으로 막힌다")
    fun rejectsAdmin() {
        // given
        val requests = realtimeRequests().map { it.with(user("1").roles("ADMIN")) }

        // when
        val statuses = requests.map { mockMvc.perform(it) }

        // then
        statuses.forEach { it.andExpect(status().isForbidden) }
    }

    private fun realtimeRequests(): List<MockHttpServletRequestBuilder> =
        listOf(
            get("/ws-mbrd/info"),
            get("/ws-mbrd/websocket").header("Upgrade", "websocket").header("Connection", "Upgrade"),
            get("/ws-mbrd/000/session1/websocket").header("Upgrade", "websocket").header("Connection", "Upgrade"),
            post("/ws-mbrd/000/session1/xhr"),
            post("/ws-mbrd/000/session1/xhr_send")
                .contentType(MediaType.TEXT_PLAIN)
                .content("""["SEND\ndestination:/topic/mbrd.editor.live\n\n\u0000"]"""),
        )
}
