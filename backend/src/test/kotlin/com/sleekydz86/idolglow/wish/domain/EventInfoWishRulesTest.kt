package com.sleekydz86.idolglow.wish.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDrawDraft
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.time.LocalDateTime

@DisplayName("공연·응모 행사 찜 규칙")
class EventInfoWishRulesTest {
    @DisplayName("R6 제목은 앞뒤 공백을 빼고 200 코드 포인트까지 받는다")
    @Test
    fun titleAcceptsTwoHundredCodePoints() {
        // given
        val raw = "  " + "가😀あ中".repeat(50) + " "

        // when
        val title = EventInfoWish.normalizeTitle(raw)

        // then
        assertEquals(200, title.codePointCount(0, title.length))
        assertEquals("가😀あ中".repeat(50), title)
    }

    @DisplayName("R6 제목이 비었거나 201 코드 포인트면 400 WISH_TITLE_INVALID 다")
    @ParameterizedTest
    @ValueSource(strings = ["", "   ", " "])
    fun blankTitleRejected(raw: String) {
        // when
        val error = assertThrows(CustomException::class.java) { EventInfoWish.normalizeTitle(raw) }

        // then
        assertEquals(WishExceptionType.TITLE_INVALID, error.getExceptionType())
    }

    @DisplayName("R6 이모지를 섞은 201 코드 포인트 제목은 거절한다")
    @Test
    fun tooLongTitleRejected() {
        // given
        val raw = "😀".repeat(201)

        // when
        val error = assertThrows(CustomException::class.java) { EventInfoWish.normalizeTitle(raw) }

        // then
        assertEquals(WishExceptionType.TITLE_INVALID, error.getExceptionType())
    }

    @DisplayName("R6 이미지 주소는 http·https 500자 이하만 남기고 나머지는 비운다")
    @Test
    fun imageUrlKeepsOnlyWebAddresses() {
        // given
        val long = "https://a.test/" + "a".repeat(486)

        // when
        val kept = EventInfoWish.normalizeImageUrl(" https://img.test/a.jpg ")
        val script = EventInfoWish.normalizeImageUrl("javascript:alert(1)")
        val tooLong = EventInfoWish.normalizeImageUrl(long)

        // then
        assertEquals("https://img.test/a.jpg", kept)
        assertNull(script)
        assertEquals(501, long.length)
        assertNull(tooLong)
    }

    @DisplayName("R7 날짜는 yyyyMMdd 와 yyyy-MM-dd 를 읽고 틀린 형식은 비운다")
    @Test
    fun datesParseTwoFormats() {
        // when
        val compact = EventInfoWish.parseDate("20261231")
        val dashed = EventInfoWish.parseDate("2026-12-01")
        val wrong = EventInfoWish.parseDate("2026/12/01")
        val impossible = EventInfoWish.parseDate("20261332")

        // then
        assertEquals(LocalDate.of(2026, 12, 31), compact)
        assertEquals(LocalDate.of(2026, 12, 1), dashed)
        assertNull(wrong)
        assertNull(impossible)
    }

    @DisplayName("R9 종료일이 어제면 끝났고, 오늘이거나 없으면 끝나지 않았다")
    @Test
    fun eventEndsAfterEndDate() {
        // given
        val today = LocalDate.of(2026, 11, 30)

        // when
        val yesterday = EventInfoWish.isEventEnded(today.minusDays(1), today)
        val sameDay = EventInfoWish.isEventEnded(today, today)
        val noEnd = EventInfoWish.isEventEnded(null, today)

        // then
        assertTrue(yesterday)
        assertFalse(sameDay)
        assertFalse(noEnd)
    }

    @DisplayName("R10 응모 마감 시각과 같으면 끝났고 1초 전이면 끝나지 않았다")
    @Test
    fun luckyDrawEndsAtEntryEnd() {
        // given
        val endsAt = LocalDateTime.of(2026, 12, 1, 18, 0)
        val draw =
            LuckyDraw.create(
                LuckyDrawDraft("응모", "경품", "설명", 1, endsAt.minusDays(3), endsAt, endsAt),
            )

        // when
        val atEnd = draw.isEntryEnded(endsAt)
        val before = draw.isEntryEnded(endsAt.minusSeconds(1))

        // then
        assertTrue(atEnd)
        assertFalse(before)
    }
}
