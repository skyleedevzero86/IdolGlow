package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

@DisplayName("신고 콘텐츠 처리 이유 길이")
class ContentModerationReasonTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptedReasons")
    @DisplayName("앞뒤 공백을 뺀 1~500 코드 포인트 이유는 받는다")
    fun acceptsReasonWithinOneToFiveHundredCodePoints(
        label: String,
        raw: String,
        expected: String,
    ) {
        // given
        val input = raw

        // when
        val reason = ContentModerationRules.normalizeReason(input)

        // then
        assertEquals(expected, reason, label)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejectedReasons")
    @DisplayName("0자이거나 501 코드 포인트 이상인 이유는 MODERATION_REASON_INVALID 로 거절한다")
    fun rejectsReasonOutsideOneToFiveHundredCodePoints(
        label: String,
        raw: String?,
    ) {
        // given
        val input = raw

        // when
        val error =
            assertThrows(CustomException::class.java) {
                ContentModerationRules.normalizeReason(input)
            }

        // then
        assertEquals("MODERATION_REASON_INVALID", error.getExceptionType().errorCode, label)
        assertEquals(400, error.getExceptionType().httpStatusCode, label)
    }

    @Test
    @DisplayName("이모지는 한 글자로 센다")
    fun countsEmojiAsOneCodePoint() {
        // given
        val fiveHundredEmoji = "😀".repeat(500)

        // when
        val reason = ContentModerationRules.normalizeReason(fiveHundredEmoji)

        // then
        assertEquals(1000, reason.length)
        assertEquals(500, reason.codePointCount(0, reason.length))
    }

    companion object {
        @JvmStatic
        fun acceptedReasons(): List<Array<Any>> =
            listOf(
                arrayOf("한글 1자", "가", "가"),
                arrayOf("한글 500자", "가".repeat(500), "가".repeat(500)),
                arrayOf("이모지 500자", "😀".repeat(500), "😀".repeat(500)),
                arrayOf("일본어 500자", "あ".repeat(500), "あ".repeat(500)),
                arrayOf("중국어 500자", "中".repeat(500), "中".repeat(500)),
                arrayOf("앞뒤 공백을 빼고 500자", "  " + "가".repeat(500) + "\n", "가".repeat(500)),
                arrayOf("앞뒤 U+00A0 를 뺌", " 욕설 ", "욕설"),
            )

        @JvmStatic
        fun rejectedReasons(): List<Array<Any?>> =
            listOf(
                arrayOf("null", null),
                arrayOf("빈 문자열 0자", ""),
                arrayOf("공백만", "   "),
                arrayOf("U+00A0 만", "  "),
                arrayOf("한글 501자", "가".repeat(501)),
                arrayOf("이모지 501자", "😀".repeat(501)),
                arrayOf("일본어 501자", "あ".repeat(501)),
                arrayOf("중국어 501자", "中".repeat(501)),
            )
    }
}
