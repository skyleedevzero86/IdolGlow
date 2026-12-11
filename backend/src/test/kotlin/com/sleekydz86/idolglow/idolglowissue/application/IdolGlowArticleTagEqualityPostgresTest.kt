package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext

@DisplayName("기사 태그의 같은 태그 합치기 (PostgreSQL)")
class IdolGlowArticleTagEqualityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var applicationContext: ApplicationContext

    private lateinit var scenarios: IdolGlowArticleTagScenarios

    @BeforeEach
    fun setUp() {
        scenarios = IdolGlowArticleTagScenarios(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        scenarios.cleanup()
    }

    @DisplayName("AT5 표기만 다른 같은 태그로 고치면 오류 없이 기존 태그 줄의 표기만 바뀐다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource("kpop,KPOP", "café,cafe", "ｱｲﾄﾞﾙ,アイドル", "ＫＰＯＰ,kpop", "あいどる,アイドル", "tm,™")
    fun renamesWhenOnlySpellingChanges(
        before: String,
        after: String,
    ) {
        // given
        scenarios.update(listOf(before, "트렌드"))
        val rowIds = scenarios.tagRowIds()

        // when
        scenarios.update(listOf(after, "트렌드"))

        // then
        assertEquals(listOf(after, "트렌드"), scenarios.storedTags())
        assertEquals(rowIds, scenarios.tagRowIds())
    }

    @DisplayName("AT4 한 요청에 같은 태그가 여럿이면 오류 없이 처음 나온 표기와 순서만 남는다")
    @Test
    fun mergesSameTagsInOneRequest() {
        // given
        val tags = listOf("kpop", "트렌드", "KPOP", "Café", "케이 팝", "cafe", "케이 팝", "ｱｲﾄﾞﾙ", "アイドル")

        // when
        scenarios.update(tags)

        // then
        assertEquals(listOf("kpop", "트렌드", "Café", "케이 팝", "ｱｲﾄﾞﾙ"), scenarios.storedTags())
    }

    @DisplayName("AT3 MySQL 이 다르게 보는 태그는 함께 넣어도 모두 남는다")
    @Test
    fun keepsDifferentTags() {
        // given
        val tags = listOf("k-pop", "kpop", "ı", "i", "😀", "😃", "中", "日", "가", "각", "กิน", "กน")

        // when
        scenarios.update(tags)

        // then
        assertEquals(tags, scenarios.storedTags())
    }
}
