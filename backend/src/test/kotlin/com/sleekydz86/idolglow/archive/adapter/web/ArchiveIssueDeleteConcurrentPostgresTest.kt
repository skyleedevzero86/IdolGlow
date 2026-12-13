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

    @DisplayName("호 삭제와 글 제목 바꾸기가 동시에 와도 그 글의 마지막 변경 기록은 삭제다")
    @Test
    fun concurrentRenameStillEndsWithDeletion() {
        // given
        val articles = (1..ROUNDS).map { round -> race.classifiedArticle(round) }

        // when
        val results = articles.mapIndexed { index, article -> race.deleteWhileRenaming(article, index) to article.id }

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

    @DisplayName("호 삭제와 같은 호의 새 글 등록이 동시에 와도 호와 새 글이 하나도 남지 않는다")
    @Test
    fun concurrentAddLeavesNoArticleBehind() {
        // given
        val articles = (1..ROUNDS).map { round -> race.classifiedArticle(round) }

        // when
        val results =
            articles.mapIndexed { index, article -> Triple(race.deleteWhileAdding(article, index), article, index) }

        // then
        results.forEach { (statuses, article, round) ->
            assertEquals(ArchiveIssueDeleteRace.NO_CONTENT, statuses[0])
            assertTrue(statuses[1] in listOf(ArchiveIssueDeleteRace.CREATED, ArchiveIssueDeleteRace.NOT_FOUND))
            assertEquals(0, race.issueRows(article.issueSlug))
            assertEquals(0, race.articleRowsTitled(race.addedTitle(round)))
            assertEquals("DELETED", race.outboxRows(article.id).last().second)
        }
    }

    @DisplayName("호 삭제와 강좌 상세 넣기가 동시에 와도 강좌 상세와 글이 남지 않고 마지막 기록은 삭제다")
    @Test
    fun concurrentCoursePutLeavesNoCourseBehind() {
        // given
        val articles = (1..ROUNDS).map { round -> race.courseArticle(round) }

        // when
        val results = articles.map { article -> race.deleteWhilePuttingCourse(article) to article.id }

        // then
        results.forEach { (statuses, articleId) ->
            val rows = race.outboxRows(articleId)
            assertEquals(ArchiveIssueDeleteRace.NO_CONTENT, statuses[0])
            assertTrue(statuses[1] in listOf(ArchiveIssueDeleteRace.OK, ArchiveIssueDeleteRace.NOT_FOUND))
            assertEquals(0, race.courseRows(articleId))
            assertEquals(0, race.articleRows(articleId))
            assertEquals((1L..rows.size).toList(), rows.map { it.first })
            assertEquals("DELETED", rows.last().second)
        }
    }

    companion object {
        private const val ROUNDS = 10
    }
}
