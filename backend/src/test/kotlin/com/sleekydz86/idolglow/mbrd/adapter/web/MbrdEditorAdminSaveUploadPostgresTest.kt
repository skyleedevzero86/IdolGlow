package com.sleekydz86.idolglow.mbrd.adapter.web

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.minio.MinioClient
import io.minio.PutObjectArgs
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("관리자의 문서 저장과 이미지 업로드")
@TestPropertySource(
    properties = [
        "app.storage.minio.enabled=true",
        "app.storage.minio.endpoint=http://127.0.0.1:1",
        "app.storage.minio.bucket=editor-test",
    ],
)
class MbrdEditorAdminSaveUploadPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxed = true)
    private lateinit var minioClient: MinioClient

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        jdbcTemplate.execute(EDITOR_DOCUMENTS_DDL)
        jdbcTemplate.execute(EDITOR_ASSETS_DDL)
    }

    @Test
    @DisplayName("관리자가 이미지를 올리면 201 이고 저장소에 한 번 쓰며 파일 정보가 남는다")
    fun uploadsImage() {
        // given
        val fileName = "${UUID.randomUUID()}.png"
        val put = slot<PutObjectArgs>()
        val request =
            multipart("/api/mbrd/editor/images")
                .file(MockMultipartFile("file", fileName, "image/png", byteArrayOf(1, 2, 3)))
                .with(user("1").roles("ADMIN"))

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.size").value(3))
        verify(exactly = 1) { minioClient.putObject(capture(put)) }
        assertEquals("editor-test", put.captured.bucket())
        assertTrue(put.captured.`object`().startsWith("mbrd-editor-images/"))
        val saved =
            jdbcTemplate.queryForObject(
                "select object_key from editor_assets where original_file_name = ?",
                String::class.java,
                fileName,
            )
        assertEquals(put.captured.`object`(), saved)
    }

    @Test
    @DisplayName("관리자가 이미지 주소를 넣은 글을 임시 저장하면 201 이고 본문과 상태가 남는다")
    fun savesDraft() {
        // given
        val title = "저장 시험 ${UUID.randomUUID()}"

        // when
        val result = mockMvc.perform(saveRequest(title, "draft"))

        // then
        result.andExpect(status().isCreated)
        assertEquals(MARKDOWN to "DRAFT", storedDocument(title))
    }

    @Test
    @DisplayName("관리자가 글을 게시 저장하면 201 이고 게시 상태로 남는다")
    fun publishes() {
        // given
        val title = "게시 시험 ${UUID.randomUUID()}"

        // when
        val result = mockMvc.perform(saveRequest(title, "published"))

        // then
        result.andExpect(status().isCreated)
        assertEquals(MARKDOWN to "PUBLISHED", storedDocument(title))
    }

    private fun saveRequest(
        title: String,
        publicationStatus: String,
    ) = post("/api/mbrd/editor/draft")
        .with(user("1").roles("ADMIN"))
        .contentType(MediaType.APPLICATION_JSON)
        .content("""{"title":"$title","author":"관리자","markdown":"$MARKDOWN","status":"$publicationStatus"}""")

    private fun storedDocument(title: String): Pair<String, String> =
        jdbcTemplate.queryForObject(
            "select markdown, publication_status from editor_documents where title = ?",
            { rs, _ -> rs.getString("markdown") to rs.getString("publication_status") },
            title,
        )!!

    companion object {
        private const val MARKDOWN = "본문 ![사진](/api/mbrd/editor/images/00000000-0000-0000-0000-000000000001)"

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

        private const val EDITOR_ASSETS_DDL =
            """
            create table if not exists editor_assets (
                id uuid primary key,
                object_key varchar(255) not null unique,
                bucket_name varchar(80) not null,
                original_file_name varchar(255) not null,
                content_type varchar(160) not null,
                file_size bigint not null,
                uploaded_at timestamptz not null
            )
            """
    }
}
