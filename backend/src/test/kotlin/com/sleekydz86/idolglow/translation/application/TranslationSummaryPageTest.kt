package com.sleekydz86.idolglow.translation.application

import com.sleekydz86.idolglow.translation.application.port.out.ContentTranslationPort
import com.sleekydz86.idolglow.translation.application.port.out.TranslationCount
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import com.sleekydz86.idolglow.translation.domain.TranslationStatus
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("번역 현황 합계 목록의 서버 쪽 필터·정렬·페이지")
class TranslationSummaryPageTest {
    private val port = mockk<ContentTranslationPort>()
    private val service = TranslationSummaryPageService(port)

    private fun count(
        type: TranslationContentType,
        locale: String,
        status: TranslationStatus,
        total: Long,
    ) = TranslationCount(type, locale, status, total)

    private fun seed() {
        every { port.summary() } returns
            listOf(
                count(TranslationContentType.NOTICE, "en", TranslationStatus.VISIBLE, 5),
                count(TranslationContentType.NOTICE, "ja", TranslationStatus.REVIEW, 9),
                count(TranslationContentType.GUIDE_PLACE, "en", TranslationStatus.REVIEW, 9),
                count(TranslationContentType.GUIDE_PLACE, "zh", TranslationStatus.FAILED, 1),
                count(TranslationContentType.EVENT, "en", TranslationStatus.PENDING, 3),
            )
    }

    @DisplayName("기본 정렬은 건수가 많은 순이고 같은 건수는 유형·언어 순이다")
    @Test
    fun defaultSortIsCountDescendingWithStableTie() {
        // given
        seed()

        // when
        val result = service.page(null, null, null, null, 0, 20)

        // then
        assertEquals(
            listOf("GUIDE_PLACE-en-9", "NOTICE-ja-9", "NOTICE-en-5", "EVENT-en-3", "GUIDE_PLACE-zh-1"),
            result.items.map { "${it.type}-${it.locale}-${it.count}" },
        )
        assertEquals(5L, result.totalElements)
    }

    @DisplayName("유형 필터와 언어 필터와 상태 필터는 각각 따로 걸러낸다")
    @Test
    fun filtersApplyIndependently() {
        // given
        seed()

        // when
        val byType = service.page(TranslationContentType.GUIDE_PLACE, null, null, null, 0, 20)
        val byLocale = service.page(null, "EN", null, null, 0, 20)
        val byStatus = service.page(null, null, "review", null, 0, 20)

        // then
        assertEquals(2L, byType.totalElements)
        assertEquals(3L, byLocale.totalElements)
        assertEquals(2L, byStatus.totalElements)
    }

    @DisplayName("페이지 크기로 자르고 마지막 페이지에서는 다음이 없고 범위를 벗어난 페이지는 비어 있다")
    @Test
    fun pagesAreSlicedAtBoundaries() {
        // given
        seed()

        // when
        val first = service.page(null, null, null, null, 0, 2)
        val last = service.page(null, null, null, null, 2, 2)
        val beyond = service.page(null, null, null, null, 9, 2)

        // then
        assertEquals(3, first.totalPages)
        assertTrue(first.hasNext)
        assertEquals(1, last.items.size)
        assertFalse(last.hasNext)
        assertTrue(beyond.items.isEmpty())
        assertEquals(5L, beyond.totalElements)
    }

    @DisplayName("건수 적은 순 정렬은 기본 정렬의 반대 방향이다")
    @Test
    fun ascendingCountSort() {
        // given
        seed()

        // when
        val result = service.page(null, null, null, "count_asc", 0, 20)

        // then
        assertEquals(1L, result.items.first().count)
    }

    @DisplayName("크기가 범위를 벗어나면 1에서 100 사이로 맞추고 음수 페이지는 0으로 본다")
    @Test
    fun sizeAndPageAreClamped() {
        // given
        seed()

        // when
        val tooBig = service.page(null, null, null, null, -3, 1000)
        val tooSmall = service.page(null, null, null, null, 0, 0)

        // then
        assertEquals(100, tooBig.size)
        assertEquals(0, tooBig.page)
        assertEquals(1, tooSmall.size)
    }
}
