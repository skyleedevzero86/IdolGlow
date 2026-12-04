package com.sleekydz86.idolglow.productpackage.wishcategory.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("WISH 분류 입력 규칙")
class WishCategoryDraftTest {
    @DisplayName("K-3 한국어 이름은 코드 포인트 30자까지 받고 31자는 거절한다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun nameLengthBoundary(unit: String) {
        // when
        val accepted = draft(name = unit.repeat(30))
        val error = assertThrows(IllegalArgumentException::class.java) { draft(name = unit.repeat(31)) }

        // then
        assertEquals(30, WishCategoryDraft.codePointLength(accepted.nameKo))
        assertEquals("한국어 이름은 30자 이하여야 합니다. length=31", error.message)
    }

    @DisplayName("K-3 공백과 U+00A0 만 있는 한국어 이름은 거절한다")
    @Test
    fun blankNameRejected() {
        // when
        val error = assertThrows(IllegalArgumentException::class.java) { draft(name = " \u00A0 ") }

        // then
        assertEquals("한국어 이름은 비울 수 없습니다.", error.message)
    }

    @DisplayName("K-5 비교용 이름은 U+00A0·여러 공백을 한 칸으로 줄이고 영문을 소문자로 바꾼다")
    @Test
    fun nameKeyNormalizes() {
        // when
        val result = draft(name = "  Color\u00A0\u00A0Lab  분석 ")

        // then
        assertEquals("Color Lab 분석", result.nameKo)
        assertEquals("color lab 분석", result.nameKey)
    }

    @DisplayName("K-5 터키어 İ 는 언어 설정과 상관없이 같은 비교용 이름을 만든다")
    @Test
    fun dottedCapitalIUsesRootLocale() {
        // when
        val result = draft(name = "İstanbul")

        // then
        assertEquals("İstanbul".lowercase(java.util.Locale.ROOT), result.nameKey)
    }

    @DisplayName("K-4 일본어·중국어 이름은 비우면 없음이고 31자는 거절한다")
    @Test
    fun otherLanguageNames() {
        // when
        val empty = draft(nameJa = "  ", nameZh = null)
        val filled = draft(nameJa = "カラー分析", nameZh = "色彩分析")
        val error = assertThrows(IllegalArgumentException::class.java) { draft(nameZh = "色".repeat(31)) }

        // then
        assertEquals(null, empty.nameJa)
        assertEquals("カラー分析", filled.nameJa)
        assertEquals("色彩分析", filled.nameZh)
        assertEquals("중국어 이름은 30자 이하여야 합니다. length=31", error.message)
    }

    @DisplayName("K-6 태그 분류는 태그가 하나도 없으면 거절하고 겹친 태그는 하나로 남긴다")
    @Test
    fun tagRules() {
        // when
        val error = assertThrows(IllegalArgumentException::class.java) { draft(tags = listOf(" ", "\u00A0")) }
        val result = draft(tags = listOf("스파", " 스파 ", "헤드스파"))

        // then
        assertEquals("태그로 고르는 분류는 태그가 1개 이상 20개 이하여야 합니다. count=0", error.message)
        assertEquals(listOf("스파", "헤드스파"), result.tags)
    }

    @DisplayName("K-6 태그는 20개·50자까지 받고 21개·51자는 거절한다")
    @Test
    fun tagLimits() {
        // when
        val twenty = draft(tags = (1..20).map { "태그$it" })
        val countError = assertThrows(IllegalArgumentException::class.java) { draft(tags = (1..21).map { "태그$it" }) }
        val fifty = draft(tags = listOf("가".repeat(50)))
        val lengthError = assertThrows(IllegalArgumentException::class.java) { draft(tags = listOf("가".repeat(51))) }

        // then
        assertEquals(20, twenty.tags.size)
        assertEquals("태그로 고르는 분류는 태그가 1개 이상 20개 이하여야 합니다. count=21", countError.message)
        assertEquals(1, fifty.tags.size)
        assertEquals("태그는 50자 이하여야 합니다. tag=${"가".repeat(51)}", lengthError.message)
    }

    @DisplayName("K-2 할인 중·뜨거워 분류는 태그 없이 받고 보낸 태그는 버린다")
    @Test
    fun nonTagFiltersIgnoreTags() {
        // when
        val hot = draft(filterType = WishCategoryFilterType.HOT, tags = null)
        val sale = draft(filterType = WishCategoryFilterType.EVENT_SALE, tags = listOf("무시"))

        // then
        assertEquals(emptyList<String>(), hot.tags)
        assertEquals(emptyList<String>(), sale.tags)
    }

    @DisplayName("K-7 순서는 0 은 받고 -1 은 거절하며 없으면 0 이다")
    @Test
    fun sortOrderBoundary() {
        // when
        val zero = draft(sortOrder = 0)
        val missing = draft(sortOrder = null)
        val error = assertThrows(IllegalArgumentException::class.java) { draft(sortOrder = -1) }

        // then
        assertEquals(0, zero.sortOrder)
        assertEquals(0, missing.sortOrder)
        assertEquals("순서는 0 이상이어야 합니다. sortOrder=-1", error.message)
    }

    @DisplayName("K-8 아이콘은 / 경로와 https 주소만 받는다")
    @Test
    fun iconAllowList() {
        // when
        val path = draft(iconUrl = "/home-menu/flame.png")
        val https = draft(iconUrl = "https://cdn.example.com/a.png")
        val rejected =
            listOf("//evil.example.com/a.png", "http://cdn.example.com/a.png", "javascript:alert(1)").map {
                assertThrows(IllegalArgumentException::class.java) { draft(iconUrl = it) }.message
            }

        // then
        assertEquals("/home-menu/flame.png", path.iconUrl)
        assertEquals("https://cdn.example.com/a.png", https.iconUrl)
        assertEquals(List(3) { "아이콘 주소는 / 로 시작하는 사이트 경로 또는 https 주소여야 합니다." }, rejected)
    }

    @DisplayName("K-1 묶음과 거르는 방식은 정해진 값만 받는다")
    @Test
    fun enumsRejectUnknown() {
        // when
        val group = assertThrows(IllegalArgumentException::class.java) { WishCategoryGroup.parse("ASIA") }
        val filter = assertThrows(IllegalArgumentException::class.java) { WishCategoryFilterType.parse("") }

        // then
        assertEquals("묶음은 TRAVEL, BEAUTY 중 하나여야 합니다. group=ASIA", group.message)
        assertEquals("거르는 방식은 TAG, EVENT_SALE, HOT 중 하나여야 합니다. filterType=", filter.message)
        assertEquals(WishCategoryGroup.BEAUTY, WishCategoryGroup.parse(" beauty "))
    }

    @Suppress("LongParameterList")
    private fun draft(
        name: String = "색상 분석",
        filterType: WishCategoryFilterType = WishCategoryFilterType.TAG,
        nameJa: String? = null,
        nameZh: String? = null,
        tags: List<String>? = listOf("색상 분석"),
        sortOrder: Int? = 10,
        iconUrl: String? = null,
    ): WishCategoryDraft =
        WishCategoryDraft.of(WishCategoryGroup.TRAVEL, filterType, name, null, nameJa, nameZh, tags, sortOrder, iconUrl)
}
