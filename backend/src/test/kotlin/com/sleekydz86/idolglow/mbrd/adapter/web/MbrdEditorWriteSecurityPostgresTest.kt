package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("공지·이벤트 문서 편집 API 권한")
class MbrdEditorWriteSecurityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        jdbcTemplate.execute(EDITOR_DOCUMENTS_DDL)
    }

    @Test
    @DisplayName("로그인하지 않으면 문서 저장·삭제·이미지 업로드가 401 로 막힌다")
    fun rejectsAnonymousWrites() {
        // given
        val requests = writeRequests()

        // when
        val results = requests.map { mockMvc.perform(it) }

        // then
        results.forEach { it.andExpect(status().isUnauthorized) }
    }

    @Test
    @DisplayName("관리자가 아닌 회원은 문서 저장·삭제·이미지 업로드가 403 으로 막힌다")
    fun rejectsMemberWrites() {
        // given
        val requests = writeRequests().map { it.with(user("1").roles("USER")) }

        // when
        val results = requests.map { mockMvc.perform(it) }

        // then
        results.forEach { it.andExpect(status().isForbidden) }
    }

    @Test
    @DisplayName("관리자는 권한 검사를 통과해 없는 문서 삭제에서 400 을 받는다")
    fun letsAdminReachDelete() {
        // given
        val request = delete("/api/mbrd/editor/documents/${UUID.randomUUID()}").with(user("1").roles("ADMIN"))

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isBadRequest)
    }

    @Test
    @DisplayName("로그인하지 않아도 게시 문서 목록은 200 으로 볼 수 있다")
    fun keepsPublicListOpen() {
        // given
        val request = get("/api/mbrd/editor/documents")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isOk)
    }

    @Test
    @DisplayName("로그인하지 않아도 조회수 기록은 권한 검사를 통과해 없는 문서에서 400 을 받는다")
    fun keepsViewCountOpen() {
        // given
        val request = post("/api/mbrd/editor/documents/${UUID.randomUUID()}/view")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isBadRequest)
    }

    private fun writeRequests(): List<AbstractMockHttpServletRequestBuilder<*>> =
        listOf(
            post("/api/mbrd/editor/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"권한 시험","author":"관리자","markdown":"본문"}"""),
            delete("/api/mbrd/editor/documents/${UUID.randomUUID()}"),
            multipart("/api/mbrd/editor/images")
                .file(MockMultipartFile("file", "a.png", "image/png", byteArrayOf(1, 2, 3))),
        )

    companion object {
        private const val EDITOR_DOCUMENTS_DDL =
            """
            create table if not exists editor_documents (
                id uuid primary key,
                title varchar(120) not null,
                author varchar(60) not null,
                markdown text not null,
                tags_json jsonb not null default '[]'::jsonb,
                updated_at timestamptz not null,
                embedding text not null,
                publication_status varchar(20) not null default 'PUBLISHED',
                url_slug varchar(180),
                introduction text,
                thumbnail_image_url text,
                view_count bigint not null default 0
            )
            """
    }
}
