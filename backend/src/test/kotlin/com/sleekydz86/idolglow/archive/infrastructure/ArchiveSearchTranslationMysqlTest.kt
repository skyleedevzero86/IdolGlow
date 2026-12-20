package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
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

@DisplayName("MySQL 에서 검색 색인용 공개 번역 읽기")
class ArchiveSearchTranslationMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var adapter: ArchiveSearchTranslationJdbcAdapter

    private lateinit var seed: ArchiveSearchTranslationSeed

    private lateinit var fixture: GlowFeedFixture

    @BeforeEach
    fun setUp() {
        seed = ArchiveSearchTranslationSeed(jdbcTemplate)
        fixture = GlowFeedFixture(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        seed.clean()
        fixture.cleanup()
    }

    @DisplayName("공개 번역만 언어별로 읽고 글은 주소로 이어 붙이며 일본어와 중국어 글자를 그대로 돌려준다")
    @Test
    fun readsVisibleTranslationsOnMysql() {
        // given
        val article = fixture.article(LocalDate.now(), "${fixture.token} 성수 글")
        val japanese = """{"title":"聖水の記事","kicker":"k","summary":"韓牛 🍖"}"""
        seed.translation("ARTICLE", article.key, "ja", "VISIBLE", japanese)
        seed.translation("ARTICLE", article.key, "zh", "REVIEW", """{"title":"圣水文章"}""")
        seed.translation("GUIDE_PLACE", PLACE_KEY, "zh", "VISIBLE", """{"name":"圣水 韩牛烤肉"}""")

        // when
        val articles = adapter.visibleFor(ArchiveTargetType.ARTICLE, listOf(article.id))
        val places = adapter.visibleFor(ArchiveTargetType.GUIDE_PLACE, listOf(PLACE_KEY.toLong()))

        // then
        assertEquals(mapOf(article.id to mapOf("ja" to ArchiveSearchTranslation("聖水の記事", "韓牛 🍖"))), articles)
        assertEquals(mapOf(PLACE_KEY.toLong() to mapOf("zh" to ArchiveSearchTranslation("圣水 韩牛烤肉", null))), places)
    }

    companion object {
        private const val PLACE_KEY = "987654321"
    }
}
