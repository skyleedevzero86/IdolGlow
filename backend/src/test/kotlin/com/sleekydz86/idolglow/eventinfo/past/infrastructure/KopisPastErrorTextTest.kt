package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("KOPIS 오류 글 가리기")
class KopisPastErrorTextTest {
    @DisplayName("인증키와 토큰과 주소를 가리고 나머지 글은 남긴다")
    @ParameterizedTest
    @CsvSource(
        "등록되지 않은 키 my-key 입니다,등록되지 않은 키 *** 입니다",
        "service=abc 오류,service=*** 오류",
        "accessToken: abc 오류,accessToken=*** 오류",
        "Bearer abc 오류,*** 오류",
        "주소 https://kopis.or.kr/a?service=abc 오류,주소 [주소 가림] 오류",
        "값 0123456789abcdef0123 오류,값 *** 오류",
        "SERVICE KEY IS NOT REGISTERED,SERVICE KEY IS NOT REGISTERED",
    )
    fun masksSecrets(
        raw: String,
        expected: String,
    ) {
        // given
        // when
        val safe = KopisPastErrorText.safe(raw) { it.replace("my-key", "***") }

        // then
        assertEquals(expected, safe)
    }

    @DisplayName("500자까지만 남기고 이모지를 반으로 자르지 않는다")
    @Test
    fun limitsLength() {
        // given
        val exact = "가".repeat(500)
        val emojiAtEdge = "가".repeat(499) + "😀"

        // when
        val results = listOf(exact, exact + "나", emojiAtEdge).map { raw -> KopisPastErrorText.safe(raw) { it } }

        // then
        assertEquals(listOf(exact, exact, "가".repeat(499)), results)
    }
}
