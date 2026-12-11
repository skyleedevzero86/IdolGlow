package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.context.WebApplicationContext

@DisplayName("호 삭제와 글 분류 변경이 동시에 올 때의 아카이브 변경 기록 (PostgreSQL)")
class ArchiveIssueDeleteConcurrentPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    private lateinit var race: ArchiveIssueDeleteRace

    @BeforeEach
    fun setUp() {
        race = ArchiveIssueDeleteRace(context)
    }

    @AfterEach
    fun tearDown() {
        race.cleanup()
    }

    @DisplayName("호 삭제와 분류 변경이 동시에 와도 변경 기록의 버전이 겹치지 않고 마지막 기록은 삭제다")
    @Test
    fun concurrentIssueDeleteEndsWithDeletion() {
        // given
        val articles = (1..ROUNDS).map { round -> race.classifiedArticle(round) }

        // when
        val results = articles.map { article -> race.deleteWhileClassifying(article) to article.id }

        // then
        results.forEach { (statuses, articleId) ->
            val rows = race.outboxRows(articleId)
            assertEquals(ArchiveIssueDeleteRace.NO_CONTENT, statuses[0])
            assertTrue(statuses[1] in listOf(ArchiveIssueDeleteRace.OK, ArchiveIssueDeleteRace.NOT_FOUND))
            assertEquals((1L..rows.size).toList(), rows.map { it.first })
            assertEquals("DELETED", rows.last().second)
            assertEquals(0, race.articleRows(articleId))
        }
    }

    companion object {
        private const val ROUNDS = 10
    }
}
