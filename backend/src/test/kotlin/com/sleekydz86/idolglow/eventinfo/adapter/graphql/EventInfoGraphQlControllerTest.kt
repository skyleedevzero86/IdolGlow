package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.adapter.FestivalFeed
import com.sleekydz86.idolglow.eventinfo.adapter.web.dto.FestivalEventResponse
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("공연 정보 GraphQL 조회")
class EventInfoGraphQlControllerTest {
    private val feed = mockk<FestivalFeed>()
    private val controller = EventInfoGraphQlController(feed)

    @DisplayName("F2 개수 0 은 1, 51 은 50, 쪽 번호 0 은 1 로 바꿔 부른다")
    @Test
    fun clampsPaging() {
        // given
        every { feed.festivals(any(), any(), any(), any()) } returns emptyList()

        // when
        controller.eventInfoFestivals(DATE, pageNo = 0, numOfRows = 0, lang = null)
        controller.eventInfoFestivals(DATE, pageNo = 2, numOfRows = 51, lang = null)
        controller.eventInfoFestivals(DATE, pageNo = 3, numOfRows = 50, lang = null)

        // then
        verify { feed.festivals(DATE, 1, 1, null) }
        verify { feed.festivals(DATE, 2, 50, null) }
        verify { feed.festivals(DATE, 3, 50, null) }
    }

    @DisplayName("F2 인자를 안 주면 쪽 1, 개수 20 이다")
    @Test
    fun defaults() {
        // given
        every { feed.festivals(any(), any(), any(), any()) } returns emptyList()

        // when
        controller.eventInfoFestivals(null, pageNo = null, numOfRows = null, lang = null)

        // then
        verify { feed.festivals(null, 1, 20, null) }
    }

    @DisplayName("F4 lang 인자를 요청 언어로 넘기고, 없으면 원문 그대로 둔다")
    @Test
    fun passesLanguage() {
        // given
        every { feed.festivals(any(), any(), any(), any()) } returns emptyList()

        // when
        controller.eventInfoFestivals(DATE, 1, 20, lang = "ja-JP")
        controller.eventInfoFestivals(DATE, 1, 20, lang = " ")

        // then
        verify { feed.festivals(DATE, 1, 20, "ja") }
        verify { feed.festivals(DATE, 1, 20, null) }
    }

    @DisplayName("F2·F5 부품이 준 항목과 순서를 칸 그대로 돌려준다")
    @Test
    fun returnsFeedItems() {
        // given
        val item =
            FestivalEventResponse(
                contentId = "k1",
                title = "공연",
                address = "서울",
                eventStartDate = DATE,
                eventEndDate = DATE,
                thumbnailImageUrl = null,
                imageUrl = null,
                mapX = 127.0,
                mapY = 37.5,
                phone = null,
                detailUrl = null,
                category = null,
                synopsis = null,
                source = "KOPIS",
            )
        every { feed.festivals(any(), any(), any(), any()) } returns listOf(item, item.copy(contentId = "k2"))

        // when
        val result = controller.eventInfoFestivals(DATE, 1, 20, null)

        // then
        assertEquals(listOf("k1", "k2"), result.map { it.contentId })
        assertEquals(127.0, result.first().mapX)
    }

    private companion object {
        const val DATE = "20261205"
    }
}
