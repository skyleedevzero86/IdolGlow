package com.sleekydz86.idolglow.idolglowissue.infrastructure

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArticleRankingPort
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveGroup
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveSubMenu
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleSort
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDate

@DisplayName("아카이브 탭 글 목록 쿼리 (MySQL)")
class IdolGlowArticleRankingMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var idolGlowArticleRankingPort: IdolGlowArticleRankingPort

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var fixture: GlowFeedFixture

    private val memberIds = mutableListOf<Long>()

    private val today: LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    @BeforeEach
    fun setUp() {
        fixture = GlowFeedFixture(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        fixture.cleanup()
        memberIds.forEach { jdbcTemplate.update("delete from users where id = ?", it) }
    }

    @DisplayName("최신순·인기순·공감순 모두 묶음과 하위 메뉴로 거른 발행 글만 세고 정렬한다")
    @Test
    fun sortsAndCountsWithinFilteredTab() {
        // given
        val mustEat = ArchiveArticleFilter(ArchiveGroup.TRAVEL, ArchiveSubMenu.MUST_EAT)
        val before = find(IdolGlowArticleSort.LATEST, mustEat, emptyList()).second
        val fewLikes = fixture.article(today, "${fixture.token} 공감 적은 맛집 글 😀 日本語")
        val manyLikes = fixture.article(today.minusDays(1), "${fixture.token} 공감 많은 맛집 글")
        val manyViews = fixture.article(today.minusDays(2), "${fixture.token} 조회 많은 맛집 글")
        val scheduled = fixture.article(today.plusMonths(1), "${fixture.token} 예약 맛집 글")
        val otherGroup = fixture.article(today, "${fixture.token} 소식 글")
        listOf(fewLikes, manyLikes, manyViews, scheduled).forEach { classify(it, ArchiveSubMenu.MUST_EAT) }
        jdbcTemplate.update("update idolglow_articles set archive_group = 'NEWS' where id = ?", otherGroup.id)
        repeat(MEMBER_COUNT) { memberIds += fixture.member().id }
        like(fewLikes, 1)
        view(fewLikes, 1)
        like(manyLikes, 5)
        view(manyViews, 8)
        like(otherGroup, 8)
        val mine = listOf(fewLikes, manyLikes, manyViews, scheduled, otherGroup).map { it.key }

        // when
        val latest = find(IdolGlowArticleSort.LATEST, mustEat, mine)
        val popular = find(IdolGlowArticleSort.POPULAR, mustEat, mine)
        val likes = find(IdolGlowArticleSort.LIKES, mustEat, mine)

        // then
        assertEquals(listOf(fewLikes.key, manyLikes.key, manyViews.key), latest.first)
        assertEquals(listOf(manyViews.key, manyLikes.key, fewLikes.key), popular.first)
        assertEquals(listOf(manyLikes.key, fewLikes.key, manyViews.key), likes.first)
        assertEquals(List(3) { before + 3 }, listOf(latest.second, popular.second, likes.second))
    }

    @DisplayName("거르지 않은 전체 목록에서도 상세 없는 추천 강좌는 세지도 보이지도 않고 다른 아카이브 글은 남는다")
    @Test
    fun leavesOutUnreadyCourseFromWholeList() {
        // given
        val before = find(IdolGlowArticleSort.LATEST, ArchiveArticleFilter.NONE, emptyList()).second
        val course = fixture.article(today, "${fixture.token} 상세 없는 강좌")
        val food = fixture.article(today.minusDays(1), "${fixture.token} 맛집 글")
        val plain = fixture.article(today.minusDays(2), "${fixture.token} 분류 없는 글")
        classify(course, ArchiveSubMenu.GLOW_RECOMMENDED_COURSE)
        classify(food, ArchiveSubMenu.MUST_EAT)
        val mine = listOf(course, food, plain).map { it.key }

        // when
        val found = IdolGlowArticleSort.entries.map { find(it, ArchiveArticleFilter.NONE, mine) }

        // then
        assertEquals(List(3) { listOf(food.key, plain.key) to before + 2 }, found)
    }

    private fun classify(
        article: GlowFeedFixture.FeedArticle,
        subMenu: ArchiveSubMenu,
    ) {
        jdbcTemplate.update(
            "update idolglow_articles set archive_group = ?, archive_sub_menu = ? where id = ?",
            subMenu.group.name,
            subMenu.name,
            article.id,
        )
    }

    private fun like(
        article: GlowFeedFixture.FeedArticle,
        count: Int,
    ) {
        memberIds.take(count).forEach {
            jdbcTemplate.update(
                "insert into content_likes (user_id, target_type, target_key, created_at, updated_at) " +
                    "values (?, 'ARTICLE', ?, now(), now())",
                it,
                article.key,
            )
        }
    }

    private fun view(
        article: GlowFeedFixture.FeedArticle,
        count: Int,
    ) {
        memberIds.take(count).forEach {
            jdbcTemplate.update(
                "insert into user_content_views (user_id, content_type, content_key, title, path, viewed_at, " +
                    "created_at, updated_at) values (?, 'ARTICLE', ?, 't', '/glow', now(), now(), now())",
                it,
                article.key,
            )
        }
    }

    private fun find(
        sort: IdolGlowArticleSort,
        filter: ArchiveArticleFilter,
        mine: List<String>,
    ): Pair<List<String>, Long> {
        val slice = idolGlowArticleRankingPort.findPublished(sort, OffsetPageRequest(0, PAGE_SIZE), today, filter)
        val keys = slice.items.map { "${it.issueSlug}/${it.articleSlug}" }.filter { it in mine }
        return keys to slice.totalElements
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val MEMBER_COUNT = 8
    }
}
