package com.sleekydz86.idolglow.eventinfo.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSearchIndexPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchHit
import com.sleekydz86.idolglow.eventinfo.domain.EventTranslation
import com.sleekydz86.idolglow.eventinfo.domain.EventTranslationOrigin
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventTranslationJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import java.time.LocalDate

@DisplayName("공연 검색 결과의 DB 재확인 (Postgres, 가짜 색인)")
@TestPropertySource(
    properties = ["app.event-search.enabled=true", "app.event-search.repair-initial-delay-ms=3600000"],
)
class EventSearchVisibilityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var eventSearchQueryService: EventSearchQueryService

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var eventTranslationJpaRepository: EventTranslationJpaRepository

    @MockkBean private lateinit var eventSearchIndexPort: EventSearchIndexPort

    private val saved = mutableListOf<EventMaster>()

    private val translations = mutableListOf<EventTranslation>()

    @AfterEach
    fun cleanUp() {
        eventTranslationJpaRepository.deleteAllInBatch(translations)
        eventMasterJpaRepository.deleteAllInBatch(saved)
    }

    @DisplayName("색인에 공개로 남아 있어도 DB 에서 병합됐거나 없는 공연은 결과에서 뺀다")
    @Test
    fun hidesMergedAndMissing() {
        // given
        save("vis-active")
        save("vis-merged", status = EventMasterStatus.MERGED)
        val hits = listOf("vis-merged", "vis-active", "vis-missing").map { hit(it) }
        every { eventSearchIndexPort.search("재확인", any()) } returns hits

        // when
        val items = eventSearchQueryService.search("재확인", "ko", 10)

        // then
        assertEquals(listOf("vis-active"), items.map { it.globalId })
    }

    @DisplayName("색인이 늦어도 제목과 장소와 기간은 DB 의 지금 값으로 보인다")
    @Test
    fun showsCurrentValues() {
        // given
        save("vis-active")
        every { eventSearchIndexPort.search("재확인", any()) } returns listOf(hit("vis-active"))

        // when
        val item = eventSearchQueryService.search("재확인", "ko", 10).single()

        // then
        assertEquals("지금 제목" to "지금 장소", item.title to item.venue)
        assertEquals(LocalDate.of(2027, 2, 1) to LocalDate.of(2027, 2, 28), item.startDate to item.endDate)
    }

    @DisplayName("색인의 번역 제목이 늦어도 DB 의 지금 번역으로 보이고 내려간 번역은 한국어 제목으로 보인다")
    @Test
    fun showsCurrentTranslations() {
        // given
        save("vis-active")
        translations +=
            eventTranslationJpaRepository.save(
                EventTranslation(
                    globalId = "vis-active",
                    locale = "en",
                    title = "Now",
                    origin = EventTranslationOrigin.PROVIDER,
                ),
            )
        val late = hit("vis-active").copy(titles = mapOf("en" to "Before", "ja" to "以前"))
        every { eventSearchIndexPort.search("재확인", any()) } returns listOf(late)

        // when
        val titles = listOf("en", "ja").map { eventSearchQueryService.search("재확인", it, 10).single().title }

        // then
        assertEquals(listOf("Now", "지금 제목"), titles)
    }

    @DisplayName("빠진 공연 때문에 한 쪽이 모자라면 더 찾아 요청한 수를 채운다")
    @Test
    fun refillsPage() {
        // given
        save("vis-merged", status = EventMasterStatus.MERGED)
        save("vis-active")
        save("vis-second")
        val hits = listOf("vis-merged", "vis-active", "vis-second").map { hit(it) }
        every { eventSearchIndexPort.search("재확인", any()) } answers { hits.take(secondArg()) }

        // when
        val items = eventSearchQueryService.search("재확인", "ko", 2)

        // then
        assertEquals(listOf("vis-active", "vis-second"), items.map { it.globalId })
    }

    private fun hit(globalId: String): EventSearchHit =
        EventSearchHit(globalId, "옛 제목", emptyMap(), "옛 장소", null, null)

    private fun save(
        globalId: String,
        status: EventMasterStatus = EventMasterStatus.ACTIVE,
    ) {
        saved +=
            eventMasterJpaRepository.save(
                EventMaster(
                    globalId = globalId,
                    title = "지금 제목",
                    normalizedTitle = "지금제목",
                    startDate = LocalDate.of(2027, 2, 1),
                    endDate = LocalDate.of(2027, 2, 28),
                    venue = "지금 장소",
                    normalizedVenue = "지금장소",
                    status = status,
                ),
            )
    }
}
