package com.sleekydz86.idolglow.groundedsearch.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.nio.charset.StandardCharsets
import java.sql.Date
import java.time.LocalDate

@DisplayName("근거 검색은 누구나 볼 수 있는 기사 내용만 내보낸다")
class GroundedArticleExposurePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var reindexService: GroundedSearchReindexService

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private val today = LocalDate.now(IdolGlowDateTimes.ZONE)

    private val title get() = "${fixture.token} 제목"

    private val body get() = "${fixture.token} 본문"

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = GlowFeedFixture(applicationContext)
        jdbcTemplate.execute("create extension if not exists pg_trgm")
        clearIndex()
    }

    @AfterEach
    fun tearDown() {
        clearIndex()
        fixture.cleanup()
    }

    @DisplayName("오늘 발행된 기사는 제목과 본문이 모두 검색된다")
    @Test
    fun publishedArticleIsFound() {
        // given
        persist(today)
        reindexService.reindex()

        // when
        val found = search()

        // then
        assertEquals(true to true, found.contains(title) to found.contains(body))
    }

    @DisplayName("발행일이 내일인 기사는 색인하지 않고 비로그인 검색에도 나오지 않는다")
    @Test
    fun unpublishedArticleIsNotIndexed() {
        // given
        persist(today.plusDays(1))
        reindexService.reindex()

        // when
        val found = search()

        // then
        assertEquals(false, found.contains(fixture.token))
        assertEquals(0, indexedRows())
    }

    @DisplayName("회원 전용 기사는 제목만 색인하고 잠긴 본문은 검색에 나오지 않는다")
    @Test
    fun lockedBodyIsNotIndexed() {
        // given
        lock(persist(today))
        reindexService.reindex()

        // when
        val found = search()

        // then
        assertEquals(true to false, found.contains(title) to found.contains(body))
        assertEquals(1, indexedRows())
    }

    @DisplayName("색인한 뒤 발행일을 내일로 미루면 다시 색인하지 않아도 검색에 나오지 않는다")
    @Test
    fun postponedArticleDisappearsWithoutReindex() {
        // given
        val article = persist(today)
        reindexService.reindex()
        val sql = "update idolglow_issues set issue_date = ? where slug = ?"
        jdbcTemplate.update(sql, Date.valueOf(today.plusDays(1)), article.issueSlug)

        // when
        val found = search()

        // then
        assertEquals(false, found.contains(fixture.token))
    }

    @DisplayName("색인한 뒤 회원 전용으로 바꾸면 다시 색인하지 않아도 본문이 검색에 나오지 않는다")
    @Test
    fun newlyLockedBodyDisappearsWithoutReindex() {
        // given
        val article = persist(today)
        reindexService.reindex()
        lock(article)

        // when
        val found = search()

        // then
        assertEquals(true to false, found.contains(title) to found.contains(body))
    }

    private fun persist(issueDate: LocalDate): GlowFeedFixture.FeedArticle {
        val article = fixture.article(issueDate, title)
        jdbcTemplate.update("update idolglow_article_sections set body = ? where article_id = ?", body, article.id)
        return article
    }

    private fun lock(article: GlowFeedFixture.FeedArticle) {
        jdbcTemplate.update("update idolglow_articles set archive_members_only = true where id = ?", article.id)
    }

    private fun search(): String =
        mockMvc
            .perform(get("/api/grounded-search").param("q", fixture.token))
            .andExpect(status().isOk)
            .andReturn()
            .response
            .getContentAsString(StandardCharsets.UTF_8)

    private fun indexedRows(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from rag_chunks where content like ?",
            Int::class.java,
            "%${fixture.token}%",
        )!!

    private fun clearIndex() {
        jdbcTemplate.update("delete from rag_chunk_embeddings")
        jdbcTemplate.update("delete from rag_chunks")
    }
}
