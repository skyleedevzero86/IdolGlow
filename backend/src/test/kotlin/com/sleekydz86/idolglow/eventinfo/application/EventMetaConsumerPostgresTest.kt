package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaSnapshot
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMetaProjectionJpaRepository
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventSourceRefJpaRepository
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.notification.infrastructure.NotificationJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID

@DisplayName("공연 메타 이벤트 소비자 (Postgres)")
class EventMetaConsumerPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var eventMetaProjectionService: EventMetaProjectionService

    @Autowired private lateinit var eventInterestAlertService: EventInterestAlertService

    @Autowired private lateinit var eventInterestService: EventInterestService

    @Autowired private lateinit var eventMetaProjectionJpaRepository: EventMetaProjectionJpaRepository

    @Autowired private lateinit var eventMasterJpaRepository: EventMasterJpaRepository

    @Autowired private lateinit var eventSourceRefJpaRepository: EventSourceRefJpaRepository

    @Autowired private lateinit var notificationJpaRepository: NotificationJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var meterRegistry: MeterRegistry

    @BeforeEach
    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from consumed_event")
        jdbcTemplate.update("delete from event_meta_projection")
        jdbcTemplate.update("delete from event_interest")
        jdbcTemplate.update("delete from notifications where type = 'EVENT_INTEREST_CHANGED'")
        jdbcTemplate.update("delete from event_source_ref where source_id like 'ALERT-%'")
    }

    @DisplayName("같은 이벤트를 두 번 받아도 한 번만 반영한다")
    @Test
    fun appliesSameEventOnce() {
        // given
        val message = metaMessage("gid-t2", version = 1, title = "첫 제목")

        // when
        val first = eventMetaProjectionService.apply(message)
        val second = eventMetaProjectionService.apply(message.copy(snapshot = metaSnapshot("다른 제목")))

        // then
        assertEquals(EventMetaApplyResult.APPLIED, first)
        assertEquals(EventMetaApplyResult.DUPLICATE, second)
        assertEquals("첫 제목", eventMetaProjectionJpaRepository.findById("gid-t2").get().title)
        assertEquals(1, consumedCount(EventMetaProjectionService.CONSUMER))
    }

    @DisplayName("v2가 먼저, v1이 나중에 오면 v2를 유지하고 버린 건수를 센다")
    @Test
    fun dropsOlderVersion() {
        // given
        val droppedBefore = staleDroppedCount()
        eventMetaProjectionService.apply(metaMessage("gid-t3", version = 2, title = "새 제목"))

        val older = metaMessage("gid-t3", version = 1, title = "옛 제목")

        // when
        val result = eventMetaProjectionService.apply(older)

        // then
        assertEquals(EventMetaApplyResult.STALE, result)
        val projection = eventMetaProjectionJpaRepository.findById("gid-t3").get()
        assertEquals(2L to "새 제목", projection.metaVersion to projection.title)
        assertEquals(1.0, staleDroppedCount() - droppedBefore)
        assertEquals("STALE", recordedResult(EventMetaProjectionService.CONSUMER, older.eventId))
    }

    @DisplayName("관심 등록한 공연의 일정이 바뀌면 알림을 한 번 보내고, 번역만 바뀌면 보내지 않는다")
    @Test
    fun alertsInterestedUserOnScheduleChange() {
        // given
        val user = saveUser()
        val globalId = savePerformance()
        eventInterestService.register(user.id, globalId)
        val scheduleChanged = metaMessage(globalId, version = 2, title = "관심 공연", changed = listOf("startDate"))
        val translationChanged = metaMessage(globalId, version = 3, title = "관심 공연", changed = listOf("translation"))

        // when
        val first = eventInterestAlertService.handle(scheduleChanged)
        val duplicate = eventInterestAlertService.handle(scheduleChanged)
        val ignored = eventInterestAlertService.handle(translationChanged)

        // then
        assertEquals(
            listOf(EventMetaApplyResult.APPLIED, EventMetaApplyResult.DUPLICATE, EventMetaApplyResult.IGNORED),
            listOf(first, duplicate, ignored),
        )
        val alerts = notificationJpaRepository.findAllByUserIdOrderByCreatedAtDesc(user.id)
        assertEquals(listOf(NotificationType.EVENT_INTEREST_CHANGED), alerts.map { it.type })
        assertEquals("관심 공연의 일정이 바뀌었습니다.", alerts.single().message)
        val consumer = EventInterestAlertService.CONSUMER
        assertEquals("APPLIED", recordedResult(consumer, scheduleChanged.eventId))
        assertEquals("IGNORED", recordedResult(consumer, translationChanged.eventId))
    }

    @DisplayName("관심 공연 알림의 링크는 확정 연결된 원본의 상세 화면 주소이고, 원본이 없으면 행사 목록이다")
    @Test
    fun alertLinksToEventDetailPage() {
        // given
        val user = saveUser()
        val linked = savePerformance()
        val unlinked = savePerformance()
        val sourceId = "ALERT-" + UUID.randomUUID().toString().take(8)
        eventSourceRefJpaRepository.save(
            EventSourceRef.create("KOPIS_PBLPRFR", sourceId).apply {
                assignMatch(linked, EventMatchStatus.CONFIRMED, CONFIRMED_SCORE, LocalDateTime.now())
            },
        )
        eventInterestService.register(user.id, linked)
        eventInterestService.register(user.id, unlinked)

        // when
        eventInterestAlertService.handle(metaMessage(linked, version = 2, title = "연결 공연", changed = listOf("venue")))
        eventInterestAlertService.handle(
            metaMessage(unlinked, version = 2, title = "미연결 공연", changed = listOf("venue")),
        )

        // then
        val links =
            notificationJpaRepository
                .findAllByUserIdOrderByCreatedAtDesc(user.id)
                .associate { it.message to it.link }
        assertEquals("/event-info/KOPIS_PBLPRFR/$sourceId", links["연결 공연의 장소가 바뀌었습니다."])
        assertEquals("/event-info", links["미연결 공연의 장소가 바뀌었습니다."])
    }

    private fun metaMessage(
        globalId: String,
        version: Long,
        title: String,
        changed: List<String> = listOf("title"),
    ): EventMetaMessage =
        EventMetaMessage(
            eventId = UUID.randomUUID().toString(),
            eventType = "UPDATED",
            globalId = globalId,
            metaVersion = version,
            occurredAt = OffsetDateTime.now().toString(),
            changedFields = changed,
            snapshot = metaSnapshot(title),
        )

    private fun metaSnapshot(title: String): EventMetaSnapshot =
        EventMetaSnapshot(
            title = title,
            startDate = LocalDate.of(2026, 12, 1),
            endDate = LocalDate.of(2026, 12, 3),
            venue = "세종문화회관",
            status = "ACTIVE",
        )

    private fun consumedCount(consumer: String): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from consumed_event where consumer_name = ?",
            Int::class.java,
            consumer,
        )!!

    private fun recordedResult(
        consumer: String,
        eventId: String,
    ): String? =
        jdbcTemplate.queryForObject(
            "select result from consumed_event where consumer_name = ? and event_id = ?",
            String::class.java,
            consumer,
            eventId,
        )

    private fun staleDroppedCount(): Double =
        meterRegistry.find("event_meta_projection_stale_dropped").counter()?.count() ?: 0.0

    private fun saveUser(): User {
        val suffix = UUID.randomUUID().toString().take(8)
        return userJpaRepository.save(User.of(email = "interest$suffix@idolglow.test"))
    }

    private fun savePerformance(): String {
        val globalId = UUID.randomUUID().toString()
        eventMasterJpaRepository.save(
            EventMaster(
                globalId = globalId,
                title = "관심 공연",
                normalizedTitle = "관심공연${globalId.take(8)}",
                startDate = LocalDate.of(2026, 12, 1),
                endDate = LocalDate.of(2026, 12, 3),
                venue = "세종문화회관",
                normalizedVenue = "세종문화회관",
                status = EventMasterStatus.ACTIVE,
            ),
        )
        return globalId
    }

    companion object {
        private const val CONFIRMED_SCORE: Int = 100
    }
}
