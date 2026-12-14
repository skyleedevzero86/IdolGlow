package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.hamcrest.Matchers.hasItem
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("공지·이벤트 임시 저장 글 공개 범위")
class MbrdEditorDraftVisibilityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private lateinit var draftId: String

    private lateinit var draftSlug: String

    private lateinit var publishedId: String

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        jdbcTemplate.execute(EDITOR_DOCUMENTS_DDL)
        draftSlug = "draft-${UUID.randomUUID()}"
        draftId = insertDocument("DRAFT", draftSlug)
        publishedId = insertDocument("PUBLISHED", "published-${UUID.randomUUID()}")
    }

    @Test
    @DisplayName("로그인하지 않으면 임시 저장 글 목록이 403 으로 막힌다")
    fun rejectsAnonymousDraftList() {
        // given
        val request = get("/api/mbrd/editor/documents").param("status", "draft").param("size", "11")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isForbidden)
    }

    @Test
    @DisplayName("관리자가 아닌 회원은 임시 저장 글 목록이 403 으로 막힌다")
    fun rejectsMemberDraftList() {
        // given
        val request =
            get("/api/mbrd/editor/documents")
                .param("status", "draft")
                .param("size", "12")
                .with(user("1").roles("USER"))

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isForbidden)
    }

    @Test
    @DisplayName("관리자는 임시 저장 글 목록을 200 으로 보고 그 안에 임시 저장 글이 있다")
    fun showsDraftListToAdmin() {
        // given
        val request =
            get("/api/mbrd/editor/documents")
                .param("status", "draft")
                .param("size", "13")
                .with(user("1").roles("ADMIN"))

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content[*].documentId", hasItem(draftId)))
    }

    @Test
    @DisplayName("로그인하지 않으면 임시 저장 글 상세는 없는 문서처럼 400 으로 막힌다")
    fun hidesDraftDetailFromAnonymous() {
        // given
        val request = get("/api/mbrd/editor/documents/$draftId")

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("존재하지 않는 문서입니다."))
    }

    @Test
    @DisplayName("관리자가 아닌 회원은 임시 저장 글 상세가 없는 문서처럼 400 으로 막힌다")
    fun hidesDraftDetailFromMember() {
        // given
        val request = get("/api/mbrd/editor/documents/$draftId").with(user("1").roles("USER"))

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isBadRequest)
    }

    @Test
    @DisplayName("로그인하지 않으면 임시 저장 글을 주소로 불러와도 400 으로 막힌다")
    fun hidesDraftSlugFromAnonymous() {
        // given
        val request = get("/api/mbrd/editor/documents/slug/$draftSlug")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isBadRequest)
    }

    @Test
    @DisplayName("관리자는 임시 저장 글 상세를 200 으로 본다")
    fun showsDraftDetailToAdmin() {
        // given
        val request = get("/api/mbrd/editor/documents/$draftId").with(user("1").roles("ADMIN"))

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.documentId").value(draftId))
            .andExpect(jsonPath("$.status").value("draft"))
    }

    @Test
    @DisplayName("로그인하지 않아도 게시된 글 상세는 200 으로 본다")
    fun showsPublishedDetailToAnonymous() {
        // given
        val request = get("/api/mbrd/editor/documents/$publishedId")

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.documentId").value(publishedId))
    }

    @Test
    @DisplayName("로그인하지 않으면 편집기 초기 데이터가 401 로 막힌다")
    fun rejectsAnonymousBootstrap() {
        // given
        val request = get("/api/mbrd/editor/bootstrap")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isUnauthorized)
    }

    private fun insertDocument(
        status: String,
        slug: String,
    ): String {
        val id = UUID.randomUUID()
        jdbcTemplate.update(
            """
            insert into editor_documents (id, title, author, markdown, updated_at, embedding, publication_status, url_slug)
            values (?, ?, '관리자', '본문', now(), '', ?, ?)
            """.trimIndent(),
            id,
            "공개 범위 시험 $status",
            status,
            slug,
        )
        return id.toString()
    }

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
