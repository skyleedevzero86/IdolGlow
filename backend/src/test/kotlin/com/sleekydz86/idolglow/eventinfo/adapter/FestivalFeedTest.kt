package com.sleekydz86.idolglow.eventinfo.adapter

import com.sleekydz86.idolglow.eventinfo.application.EventLocalizedTextService
import com.sleekydz86.idolglow.eventinfo.application.port.incoming.FestivalEventQueryUseCase
import com.sleekydz86.idolglow.eventinfo.domain.EventLocalizedText
import com.sleekydz86.idolglow.eventinfo.domain.FestivalEvent
import com.sleekydz86.idolglow.eventinfo.infrastructure.CalendarDayEvents
import com.sleekydz86.idolglow.eventinfo.infrastructure.CultureInfoApiClient
import com.sleekydz86.idolglow.eventinfo.infrastructure.KopisPerformanceApiClient
import com.sleekydz86.idolglow.eventinfo.infrastructure.SeoulSjwPerformApiClient
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

@DisplayName("공연 정보 통합 목록 부품")
class FestivalFeedTest {
    private val tour = mockk<FestivalEventQueryUseCase>()
    private val sjw = mockk<SeoulSjwPerformApiClient>()
    private val kopis = mockk<KopisPerformanceApiClient>()
    private val culture = mockk<CultureInfoApiClient>()
    private val localized = mockk<EventLocalizedTextService>()
    private val feed = FestivalFeed(tour, sjw, kopis, culture, localized)

    @DisplayName("F3 관광공사, 그날 진행 중인 서울문화재단, KOPIS, 문화정보 캘린더 순서로 합친다")
    @Test
    fun mergesInOrder() {
        // given
        given(page = 1)

        // when
        val result = feed.festivals(DATE, pageNo = 1, numOfRows = 20, requestedLocale = null)

        // then
        assertEquals(listOf("tour-1", "sjw-on", "kopis-1", "culture-1"), result.map { it.contentId })
    }

    @DisplayName("F3 문화정보 캘린더는 1쪽에만 넣는다")
    @Test
    fun cultureOnlyOnFirstPage() {
        // given
        given(page = 2)

        // when
        val result = feed.festivals(DATE, pageNo = 2, numOfRows = 20, requestedLocale = null)

        // then
        assertEquals(listOf("tour-1", "sjw-on", "kopis-1"), result.map { it.contentId })
        verify(exactly = 0) { culture.listEventsForCalendarDayWithCompleteness(any(), any(), any()) }
    }

    @DisplayName("F1 하이픈 날짜는 숫자 8자리로 바꿔 모든 출처에 같은 날짜로 묻는다")
    @Test
    fun normalizesHyphenDate() {
        // given
        given(page = 1)

        // when
        feed.festivals("2026-12-05", pageNo = 1, numOfRows = 20, requestedLocale = null)

        // then
        verify { tour.listByDate("20261205", "20261205", 1, 20) }
        verify { kopis.listPerformances("20261205", "20261205", 1, 20, "11", "02") }
    }

    @DisplayName("F1 날짜 형식이 틀리면 기존 REST 와 같은 문구로 거절하고 출처를 부르지 않는다")
    @Test
    fun rejectsBadDate() {
        // when
        val error = assertThrows<IllegalArgumentException> { feed.festivals("2026/12/05", 1, 20, null) }

        // then
        assertEquals("date는 yyyy-MM-dd 또는 yyyyMMdd 형식이어야 합니다.", error.message)
        verify(exactly = 0) { tour.listByDate(any(), any(), any(), any()) }
    }

    @DisplayName("F4 요청 언어가 있으면 번역을 적용하고, 없으면 원문 그대로 둔다")
    @Test
    fun appliesRequestedLanguage() {
        // given
        given(page = 2)
        every { localized.resolve(any(), "en") } returns
            listOf(
                EventLocalizedText("Lantern", null, "en"),
                EventLocalizedText("Seoul show", null, "en"),
                EventLocalizedText("KOPIS show", null, "en"),
            )

        // when
        val english = feed.festivals(DATE, 2, 20, requestedLocale = "en")
        val original = feed.festivals(DATE, 2, 20, requestedLocale = null)

        // then
        assertEquals(listOf("Lantern", "Seoul show", "KOPIS show"), english.map { it.title })
        assertEquals(listOf("en", "en", "en"), english.map { it.resolvedLocale })
        assertEquals(listOf("관광 축제", "서울 공연", "KOPIS 공연"), original.map { it.title })
        verify(exactly = 1) { localized.resolve(any(), any()) }
    }

    private fun given(page: Int) {
        every { tour.listByDate(any(), any(), page, any()) } returns listOf(event("tour-1", "관광 축제", "TOUR_API"))
        every { sjw.list(page, any()) } returns
            listOf(event("sjw-on", "서울 공연", "SJW"), event("sjw-off", "끝난 공연", "SJW"))
        every { sjw.isEventActiveOnDate(any(), any()) } answers { firstArg<FestivalEvent>().contentId == "sjw-on" }
        every { kopis.listPerformances(any(), any(), page, any(), "11", "02") } returns
            listOf(event("kopis-1", "KOPIS 공연", "KOPIS"))
        every { culture.listEventsForCalendarDayWithCompleteness(any(), 1, any()) } returns
            CalendarDayEvents(listOf(event("culture-1", "문화 행사", "CULTURE")), complete = true)
    }

    private fun event(
        contentId: String,
        title: String,
        source: String,
    ): FestivalEvent =
        FestivalEvent(
            contentId = contentId,
            title = title,
            address = null,
            eventStartDate = DATE,
            eventEndDate = DATE,
            thumbnailImageUrl = null,
            imageUrl = null,
            mapX = null,
            mapY = null,
            phone = null,
            source = source,
        )

    private companion object {
        const val DATE = "20261205"
    }
}
