package com.sleekydz86.idolglow.idolglowissue.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

@DisplayName("기사 태그 비교 열쇠")
class IdolGlowArticleTagKeyTest {
    @DisplayName("AT1 AT2 MySQL 이 같다고 보는 두 태그는 열쇠가 같다")
    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("samePairs")
    fun sameTagsShareKey(
        left: String,
        right: String,
    ) {
        // given
        val pair = left to right

        // when
        val keys = IdolGlowArticleTagKey.of(pair.first) to IdolGlowArticleTagKey.of(pair.second)

        // then
        assertEquals(keys.first, keys.second)
    }

    @DisplayName("AT3 MySQL 이 다르게 보는 두 태그는 열쇠가 다르다")
    @ParameterizedTest(name = "{0} ≠ {1}")
    @MethodSource("differentPairs")
    fun differentTagsHaveDifferentKeys(
        left: String,
        right: String,
    ) {
        // given
        val pair = left to right

        // when
        val keys = IdolGlowArticleTagKey.of(pair.first) to IdolGlowArticleTagKey.of(pair.second)

        // then
        assertNotEquals(keys.first, keys.second)
    }

    companion object {
        @JvmStatic
        fun samePairs(): List<Array<String>> =
            listOf(
                arrayOf("kpop", "KPOP"),
                arrayOf("café", "cafe"),
                arrayOf("İstanbul", "istanbul"),
                arrayOf("Ａ", "A"),
                arrayOf("あいどる", "アイドル"),
                arrayOf("ゃ", "や"),
                arrayOf("ガ", "カ"),
                arrayOf("ｶﾞｰﾙ", "ガール"),
                arrayOf("ㅏ", "ᅡ"),
                arrayOf("①", "1"),
                arrayOf("Ⅳ", "IV"),
                arrayOf("ﬁ", "fi"),
                arrayOf("ß", "ss"),
                arrayOf("Æ", "AE"),
                arrayOf("œ", "oe"),
                arrayOf("ø", "o"),
                arrayOf("đ", "d"),
                arrayOf("Ł", "l"),
                arrayOf("ħ", "h"),
                arrayOf("ς", "σ"),
                arrayOf("ΑΣ", "ασ"),
                arrayOf("ё", "е"),
                arrayOf("케이 팝", "케이 팝"),
                arrayOf("  트렌드 ", "트렌드"),
                arrayOf("™", "tm"),
                arrayOf("℡", "tel"),
                arrayOf("㎒", "mhz"),
                arrayOf("ℍ", "h"),
            )

        @JvmStatic
        fun differentPairs(): List<Array<String>> =
            listOf(
                arrayOf("ı", "i"),
                arrayOf("þ", "th"),
                arrayOf("k-pop", "kpop"),
                arrayOf("k pop", "kpop"),
                arrayOf("a.b", "ab"),
                arrayOf("😀", "😃"),
                arrayOf("a😀", "a"),
                arrayOf("中", "日"),
                arrayOf("中文", "日文"),
                arrayOf("가", "각"),
                arrayOf("트렌드", "트랜드"),
                arrayOf("กิน", "กน"),
                arrayOf("क", "कु"),
            )
    }
}
