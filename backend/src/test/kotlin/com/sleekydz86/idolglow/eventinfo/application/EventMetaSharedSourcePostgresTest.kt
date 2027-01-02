package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.CollectedPerformance
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventCollectLogJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventOutboxJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventSourceRefJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventTranslationJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.time.LocalDateTime

@DisplayName("여러 공급처가 연결된 공연의 갱신 (Postgres)")
class EventMetaSharedSourcePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var eventMetaTxService: EventMetaTxService

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var eventSourceRefJpaRepository: EventSourceRefJpaRepository

    @Autowired private lateinit var eventTranslationJpaRepository: EventTranslationJpaRepository

    @Autowired private lateinit var eventCollectLogJpaRepository: EventCollectLogJpaRepository

    @Autowired private lateinit var eventOutboxJpaRepository: EventOutboxJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @BeforeEach
    fun clean() {
        jdbcTemplate.update("delete from event_interest")
        eventOutboxJpaRepository.deleteAllInBatch()
        eventTranslationJpaRepository.deleteAllInBatch()
        eventSourceRefJpaRepository.deleteAllInBatch()
        eventCollectLogJpaRepository.deleteAllInBatch()
        eventMasterJpaRepository.deleteAllInBatch()
        eventMetaTxService.upsert(kopis())
        eventMetaTxService.upsert(culture())
        eventOutboxJpaRepository.deleteAllInBatch()
    }

    @DisplayName("한 공급처의 종료일이 늘어나면 기준 공연이 갱신되고 변경 이벤트가 한 건 남는다")
    @Test
    fun extendsPeriodFromOneSource() {
        // given
        val globalId = linkedGlobalId()

        // when
        eventMetaTxService.upsert(kopis(end = EXTENDED))

        // then
        val master = onlyMaster()
        assertEquals(globalId to EXTENDED, master.globalId to master.endDate)
        assertEquals(listOf(globalId, globalId), refs().map { it.globalId })
        val message = onlyMessage()
        assertEquals("UPDATED" to listOf("endDate"), message.eventType to message.changedFields)
        assertEquals(EXTENDED, message.snapshot?.endDate)
    }

    @DisplayName("장소가 전혀 다른 이름으로 바뀌어도 연결을 유지하고 기준 공연 장소를 바꾼다")
    @Test
    fun keepsLinkWhenVenueChanges() {
        // given
        val globalId = linkedGlobalId()

        // when
        eventMetaTxService.upsert(kopis(venue = "국립극장"))

        // then
        assertEquals(globalId to "국립극장", onlyMaster().let { it.globalId to it.venue })
        assertEquals(List(2) { globalId to EventMatchStatus.CONFIRMED }, refs().map { it.globalId to it.matchStatus })
        assertEquals(listOf("venue"), onlyMessage().changedFields)
    }

    @DisplayName("제목이 바뀌어도 새 공통 번호를 만들지 않는다")
    @Test
    fun keepsGlobalIdWhenTitleChanges() {
        // given
        val globalId = linkedGlobalId()

        // when
        eventMetaTxService.upsert(kopis(title = "겨울 나그네 앙코르"))

        // then
        assertEquals(globalId to "겨울 나그네 앙코르", onlyMaster().let { it.globalId to it.title })
        assertEquals(listOf(globalId, globalId), refs().map { it.globalId })
    }

    @DisplayName("다른 공급처가 같은 값으로 늦게 따라오면 기준 공연과 이벤트는 그대로다")
    @Test
    fun ignoresLateSourceWithSameValue() {
        // given
        eventMetaTxService.upsert(kopis(end = EXTENDED))
        val version = onlyMaster().metaVersion

        // when
        eventMetaTxService.upsert(culture(end = EXTENDED))

        // then
        assertEquals(version to EXTENDED, onlyMaster().let { it.metaVersion to it.endDate })
        assertEquals(1, eventOutboxJpaRepository.count())
    }

    @DisplayName("기준 공연과 다른 표기를 쓰던 공급처의 표기 변경은 기준 공연을 덮지 않는다")
    @Test
    fun doesNotOverwriteWithOtherWording() {
        // given
        val before = onlyMaster()

        // when
        eventMetaTxService.upsert(culture(venue = "서울 서초구 예술의전당 오페라하우스"))

        // then
        val after = onlyMaster()
        assertEquals(before.venue to before.metaVersion, after.venue to after.metaVersion)
        assertEquals(listOf(before.globalId, before.globalId), refs().map { it.globalId })
        assertEquals(0, eventOutboxJpaRepository.count())
    }

    @DisplayName("두 공급처의 값이 갈리면 먼저 바꾼 공급처의 값을 유지한다")
    @Test
    fun keepsFirstChangeWhenSourcesDisagree() {
        // given
        eventMetaTxService.upsert(kopis(end = EXTENDED))

        // when
        eventMetaTxService.upsert(culture(end = EXTENDED.plusDays(7)))

        // then
        assertEquals(EXTENDED, onlyMaster().endDate)
        assertEquals(1, eventOutboxJpaRepository.count())
    }

    @DisplayName("어느 공급처에도 없는 값이 기준 공연에 남아 있으면 다음 변경 때 바로잡는다")
    @Test
    fun repairsValueNoSourceHolds() {
        // given
        jdbcTemplate.update("update event_master set end_date = ?", END.minusDays(5))

        // when
        eventMetaTxService.upsert(culture(venue = "서울 서초구 예술의전당 오페라하우스"))

        // then
        assertEquals(END, onlyMaster().endDate)
        assertEquals(listOf("endDate"), onlyMessage().changedFields)
    }

    @DisplayName("한 공급처가 날짜와 장소를 비워 보내도 기준 공연의 값은 지우지 않는다")
    @Test
    fun keepsValueWhenSourceSendsBlank() {
        // given
        val before = onlyMaster()

        // when
        eventMetaTxService.upsert(kopis().copy(venue = null, startDate = null, endDate = null))

        // then
        val after = onlyMaster()
        assertEquals(before.startDate to before.endDate, after.startDate to after.endDate)
        assertEquals(before.venue, after.venue)
        assertEquals(listOf(before.globalId, before.globalId), refs().map { it.globalId })
        assertEquals(0, eventOutboxJpaRepository.count())
    }

    @DisplayName("한 공급처가 종료일만 비워 보내면 시작일 변경만 받고 종료일은 지우지 않는다")
    @Test
    fun keepsEndDateWhenOnlyEndIsBlank() {
        // given
        val moved = START.plusDays(3)

        // when
        eventMetaTxService.upsert(kopis(start = moved).copy(endDate = null))

        // then
        assertEquals(moved to END, onlyMaster().let { it.startDate to it.endDate })
        assertEquals(listOf("startDate"), onlyMessage().changedFields)
    }

    @DisplayName("종료일 없이 온 시작일이 지금 종료일보다 늦으면 뒤집힌 기간을 만들지 않고 그대로 둔다")
    @Test
    fun keepsPeriodWhenPartialDateWouldInvertIt() {
        // when
        eventMetaTxService.upsert(kopis(start = LATER).copy(endDate = null))

        // then
        assertEquals(START to END, onlyMaster().let { it.startDate to it.endDate })
        assertEquals(0, eventOutboxJpaRepository.count())
    }

    @DisplayName("종료일을 한 번 비워 보낸 공급처가 다음에 늘어난 종료일을 보내면 기준 공연에 반영한다")
    @Test
    fun appliesEndDateAfterBlank() {
        // given
        eventMetaTxService.upsert(kopis().copy(endDate = null))

        // when
        eventMetaTxService.upsert(kopis(end = EXTENDED))

        // then
        assertEquals(START to EXTENDED, onlyMaster().let { it.startDate to it.endDate })
        assertEquals(listOf("endDate"), onlyMessage().changedFields)
    }

    @DisplayName("미뤄진 공연의 시작일만 먼저 오고 종료일이 나중에 오면 미뤄진 기간으로 바꾼다")
    @Test
    fun appliesPostponedPeriodAfterPartialDate() {
        // given
        eventMetaTxService.upsert(kopis(start = LATER).copy(endDate = null))

        // when
        eventMetaTxService.upsert(kopis(start = LATER, end = LATER.plusDays(30)))

        // then
        assertEquals(LATER to LATER.plusDays(30), onlyMaster().let { it.startDate to it.endDate })
    }

    @DisplayName("장소를 비웠던 공급처가 다른 장소를 보내면 반영하고 같은 장소의 다른 표기를 보내면 그대로 둔다")
    @Test
    fun appliesVenueAfterBlankOnlyWhenPlaceDiffers() {
        // given
        eventMetaTxService.upsert(kopis().copy(venue = null))
        eventMetaTxService.upsert(kopis())
        eventMetaTxService.upsert(culture().copy(venue = null))

        // when
        eventMetaTxService.upsert(culture())
        val afterOtherWording = onlyMaster().venue
        eventMetaTxService.upsert(culture().copy(venue = null))
        eventMetaTxService.upsert(culture(venue = "국립극장"))

        // then
        assertEquals("예술의전당" to "국립극장", afterOtherWording to onlyMaster().venue)
    }

    @DisplayName("같은 번호의 제목과 기간이 한꺼번에 바뀌면 연결을 떼고 새 공연으로 저장한다")
    @Test
    fun splitsWhenTitleAndPeriodBothChange() {
        // given
        val globalId = linkedGlobalId()

        // when
        eventMetaTxService.upsert(kopis(title = "봄의 제전", start = LATER, end = LATER.plusDays(2)))

        // then
        val moved = refs().single { it.source == KOPIS }
        assertNotEquals(globalId, moved.globalId)
        assertEquals(EventMatchStatus.CONFIRMED, moved.matchStatus)
        assertEquals(globalId, refs().single { it.source == CULTURE }.globalId)
        assertEquals("겨울 나그네", eventMasterJpaRepository.findByGlobalId(globalId)?.title)
    }

    @DisplayName("같은 번호의 지역 표시가 다른 지역으로 바뀌면 묶인 공연에 그대로 두지 않는다")
    @Test
    fun releasesWhenRegionTagChanges() {
        // given
        eventMetaTxService.upsert(kopis(title = "겨울 나그네 [서울]"))
        val globalId = linkedGlobalId()

        // when
        eventMetaTxService.upsert(kopis(title = "겨울 나그네 [부산]", venue = "부산문화회관"))

        // then
        val released = refs().single { it.source == KOPIS }
        assertEquals(null to EventMatchStatus.CANDIDATE, released.globalId to released.matchStatus)
        assertEquals(globalId, refs().single { it.source == CULTURE }.globalId)
    }

    @DisplayName("사람이 승인해 제목이 다른 채로 묶인 공연도 다음 수집에서 풀리지 않는다")
    @Test
    fun keepsApprovedLinkAfterNextCollect() {
        // given
        val globalId = linkedGlobalId()
        eventMetaTxService.upsert(tour("Winter Journey", "예술의전당"))
        approve(TOUR, globalId)

        // when
        eventMetaTxService.upsert(tour("Winter Journey", "서울 예술의전당 콘서트홀"))

        // then
        val approved = refs().single { it.source == TOUR }
        assertEquals(globalId to EventMatchStatus.CONFIRMED, approved.globalId to approved.matchStatus)
        assertEquals("겨울 나그네", eventMasterJpaRepository.findByGlobalId(globalId)?.title)
    }

    private fun approve(
        source: String,
        globalId: String,
    ) {
        transactionTemplate.executeWithoutResult {
            eventSourceRefJpaRepository
                .findAll()
                .single { it.source == source }
                .assignMatch(globalId, EventMatchStatus.CONFIRMED, 100, LocalDateTime.now())
        }
    }

    private fun linkedGlobalId(): String = refs().mapNotNull { it.globalId }.toSet().single()

    private fun refs(): List<EventSourceRef> = eventSourceRefJpaRepository.findAll().sortedBy { it.id }

    private fun onlyMaster(): EventMaster = eventMasterJpaRepository.findAll().single()

    private fun onlyMessage(): EventMetaMessage =
        objectMapper.readValue(eventOutboxJpaRepository.findAll().single().payload, EventMetaMessage::class.java)

    private fun kopis(
        title: String = "겨울 나그네",
        venue: String = "예술의전당",
        start: LocalDate = START,
        end: LocalDate = END,
    ): CollectedPerformance = performance(KOPIS, title, venue, start, end)

    private fun culture(
        venue: String = "서울 서초구 예술의전당",
        end: LocalDate = END,
    ): CollectedPerformance = performance(CULTURE, "겨울 나그네", venue, START, end)

    private fun tour(
        title: String,
        venue: String,
    ): CollectedPerformance = performance(TOUR, title, venue, START, END)

    private fun performance(
        source: String,
        title: String,
        venue: String,
        start: LocalDate,
        end: LocalDate,
    ): CollectedPerformance =
        CollectedPerformance(
            source = source,
            sourceId = "$source-1",
            title = title,
            venue = venue,
            startDate = start,
            endDate = end,
            rawPayload = "$source|$title|$venue|$start|$end",
        )

    companion object {
        private const val KOPIS = "KOPIS_PBLPRFR"
        private const val CULTURE = "CULTURE_INFO"
        private const val TOUR = "TOUR_FESTIVAL"
        private val START: LocalDate = LocalDate.of(2026, 12, 1)
        private val END: LocalDate = LocalDate.of(2026, 12, 31)
        private val EXTENDED: LocalDate = LocalDate.of(2027, 1, 31)
        private val LATER: LocalDate = LocalDate.of(2027, 5, 1)
    }
}
