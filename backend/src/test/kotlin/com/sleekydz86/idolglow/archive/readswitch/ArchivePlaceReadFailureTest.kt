package com.sleekydz86.idolglow.archive.readswitch

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillTargets
import com.sleekydz86.idolglow.archive.application.ArchivePlaceContentCodec
import com.sleekydz86.idolglow.archive.application.ArchivePlaceDriftMonitor
import com.sleekydz86.idolglow.archive.application.ArchivePlaceProjectionWriter
import com.sleekydz86.idolglow.archive.application.ArchivePlaceQueryService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceReadMetrics
import com.sleekydz86.idolglow.archive.application.ArchivePlaceReconciler
import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchTxService
import com.sleekydz86.idolglow.archive.application.ArchiveStreamProperties
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlacePair
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlaceProjectionReadPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePublishedPlaceRow
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveReadRoutePort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadRoute
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.transaction.CannotCreateTransactionException
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@DisplayName("안내 장소 읽기 전환의 장애 처리")
class ArchivePlaceReadFailureTest {
    private val placeService = mockk<ArchiveGuidePlaceService>()
    private val routePort = mockk<ArchiveReadRoutePort>()
    private val readPort = mockk<ArchivePlaceProjectionReadPort>()
    private val registry = SimpleMeterRegistry()
    private val metrics = ArchivePlaceReadMetrics(registry)
    private val codec = ArchivePlaceContentCodec(ObjectMapper())
    private val queryService = ArchivePlaceQueryService(placeService, routePort, readPort, codec, metrics)
    private val reconciler = ArchivePlaceReconciler(readPort, codec)
    private val original = listOf(mockk<ArchiveGuidePlaceResponse>())

    @DisplayName("전환 값을 읽지 못하면 원본에서 읽고 조회용 표는 열지 않는다")
    @Test
    fun routeFailureReadsOriginal() {
        // given
        every { routePort.currentSource(FOOD) } throws DataAccessResourceFailureException("연결 실패")
        every { placeService.findPlaces("FOOD", true) } returns original

        // when
        val result = queryService.findPublished("FOOD")

        // then
        assertEquals(original, result)
        verify(exactly = 0) { readPort.findPublishedRows(any()) }
    }

    @DisplayName("조회용 표 읽기가 실패하면 원본에서 읽고 실패 횟수를 센다")
    @Test
    fun projectionFailureReadsOriginal() {
        // given
        every { routePort.currentSource(FOOD) } returns ArchiveReadSource.PROJECTION
        every { readPort.findPublishedRows(FOOD) } throws DataAccessResourceFailureException("연결 실패")
        every { placeService.findPlaces("FOOD", true) } returns original

        // when
        val result = queryService.findPublished("FOOD")

        // then
        assertEquals(original, result)
        assertEquals(1.0, fallbacks("ERROR"))
    }

    @DisplayName("원본으로 돌아간 요청은 모두 세지만 경고 로그는 종류와 이유마다 잠깐에 한 번만 남긴다")
    @Test
    fun fallbackLogIsLimited() {
        // given
        every { routePort.currentSource(any()) } returns ArchiveReadSource.PROJECTION
        every { readPort.findPublishedRows(any()) } returns listOf(ArchivePublishedPlaceRow(1, 2, 1, false, "{}"))
        every { placeService.findPlaces(any(), true) } returns original
        val logger = LoggerFactory.getLogger(ArchivePlaceQueryService::class.java) as Logger
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(appender)

        // when
        repeat(50) { queryService.findPublished("FOOD") }
        queryService.findPublished("METRO")
        logger.detachAppender(appender)

        // then
        assertEquals(50.0, fallbacks("VERSION"))
        assertEquals(2, appender.list.count { it.level == Level.WARN })
    }

    @DisplayName("변경 전달이 꺼져 있으면 대조하지 않고 전환을 거절하며 기록을 남기지 않는다")
    @Test
    fun disabledStreamBlocksSwitch() {
        // given
        val audit = mockk<AdminAuditService>()
        val properties = ArchiveStreamProperties(enabled = false)
        val service = ArchiveReadSwitchTxService(routePort, reconciler, properties, audit, ObjectMapper())
        val route = ArchiveReadRoute(FOOD)
        every { routePort.findForUpdate(FOOD) } returns route

        // when
        val error = assertThrows<CustomException> { service.change(FOOD, ArchiveReadSource.PROJECTION, "시험") }

        // then
        assertEquals(ArchiveExceptionType.READ_SWITCH_STREAM_DISABLED, error.getExceptionType())
        assertEquals(ArchiveReadSource.ORIGINAL to 0L, route.source to route.version)
        verify(exactly = 0) { readPort.findPairs(any()) }
    }

    @DisplayName("뒤처진 장소를 계속 고쳐도 뒤처진 시간은 처음 발견한 때부터 잰다")
    @Test
    fun driftAgeSurvivesNewChanges() {
        // given
        val monitor = monitor()
        val place = place(updatedAt = START)
        every { readPort.findPairs(FOOD) } returns listOf(ArchivePlacePair(place, null))

        // when
        monitor.checkAt(START)
        every { place.updatedAt } returns START.plusSeconds(240)
        monitor.checkAt(START.plusSeconds(240))
        every { place.updatedAt } returns START.plusSeconds(480)
        monitor.checkAt(START.plusSeconds(480))
        val behind = metrics.drift(FOOD)
        every { readPort.findPairs(FOOD) } returns emptyList()
        monitor.checkAt(START.plusSeconds(500))
        every { readPort.findPairs(FOOD) } returns listOf(ArchivePlacePair(place, null))
        monitor.checkAt(START.plusSeconds(510))

        // then
        assertEquals(1 to 480L, behind.count to behind.oldestSeconds)
        assertEquals(30L, metrics.drift(FOOD).oldestSeconds)
    }

    @DisplayName("차이가 100건을 넘어도 가장 오래된 시간을 놓치지 않는다")
    @Test
    fun driftAgeSeesEveryDifference() {
        // given
        val monitor = monitor()
        val recent = (1L..150L).map { ArchivePlacePair(place(it, START.plusSeconds(590)), null) }
        val oldest = ArchivePlacePair(place(999, START), null)
        every { readPort.findPairs(FOOD) } returns recent + oldest

        // when
        monitor.checkAt(START.plusSeconds(600))

        // then
        assertEquals(151 to 600L, metrics.drift(FOOD).count to metrics.drift(FOOD).oldestSeconds)
        assertEquals(100, reconciler.reconcile(FOOD).differences.size)
    }

    @DisplayName("한 종류의 대조가 연결을 얻지 못해도 다른 종류는 대조한다")
    @Test
    fun monitorContinuesAfterFailure() {
        // given
        val monitor = monitor()
        every { readPort.findPairs(FOOD) } throws CannotCreateTransactionException("연결 없음")
        val missing = ArchivePlacePair(place(updatedAt = START), null)
        every { readPort.findPairs(ArchiveGuidePlaceKind.METRO) } returns listOf(missing)

        // when
        monitor.checkAt(START.plusSeconds(10))

        // then
        assertEquals(1, metrics.drift(ArchiveGuidePlaceKind.METRO).count)
    }

    @DisplayName("조회용 표 읽기 실패가 5분에 5건이면 복귀 기준을 알리고 4건이거나 5분이 지나면 알리지 않는다")
    @Test
    fun readFailuresReachRevertCriterion() {
        // given
        val monitor = monitor()
        val logger = LoggerFactory.getLogger(ArchivePlaceDriftMonitor::class.java) as Logger
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(appender)

        // when
        repeat(4) { metrics.fellBack(FOOD, "ERROR") }
        repeat(50) { metrics.fellBack(FOOD, "VERSION") }
        val errors =
            listOf(0L, 60L, 120L, 359L, 420L).map { seconds ->
                if (seconds == 60L) metrics.fellBack(FOOD, "ERROR")
                monitor.checkAt(START.plusSeconds(seconds))
                appender.list.count { it.level == Level.ERROR }
            }
        logger.detachAppender(appender)

        // then
        assertEquals(listOf(0, 1, 2, 2, 2), errors)
    }

    @DisplayName("채우다가 연결을 얻지 못한 장소는 실패 목록에 남기고 나머지는 채운다")
    @Test
    fun backfillKeepsGoingAfterFailure() {
        // given
        val targets = mockk<ArchivePlaceBackfillTargets>()
        val writer = mockk<ArchivePlaceProjectionWriter>()
        every { targets.idsOf(FOOD) } returns listOf(1, 2, 3)
        every { writer.syncFromOriginal(1) } returns true
        every { writer.syncFromOriginal(2) } throws CannotCreateTransactionException("연결 없음")
        every { writer.syncFromOriginal(3) } returns false

        // when
        val result = ArchivePlaceBackfillService(targets, writer).backfill("FOOD")

        // then
        assertEquals(listOf(2L), result.failedPlaceIds)
        assertEquals(1 to 1, result.changed to result.unchanged)
    }

    private fun monitor(): ArchivePlaceDriftMonitor {
        every { routePort.currentSource(any()) } returns ArchiveReadSource.PROJECTION
        every { readPort.findPairs(any()) } returns emptyList()
        every { readPort.findOrphans(any()) } returns emptyList()
        return ArchivePlaceDriftMonitor(routePort, reconciler, metrics)
    }

    private fun ArchivePlaceDriftMonitor.checkAt(now: LocalDateTime) {
        clock = Clock.fixed(now.atZone(ZONE).toInstant(), ZONE)
        check()
    }

    private fun place(
        id: Long = 1,
        updatedAt: LocalDateTime,
    ): ArchiveGuidePlace =
        mockk {
            every { this@mockk.id } returns id
            every { published } returns true
            every { this@mockk.updatedAt } returns updatedAt
        }

    private fun fallbacks(reason: String): Double =
        registry
            .get(ArchivePlaceReadMetrics.READ)
            .tags("kind", "FOOD", "source", "fallback", "reason", reason)
            .counter()
            .count()

    companion object {
        private val FOOD = ArchiveGuidePlaceKind.FOOD
        private val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        private val START: LocalDateTime = LocalDateTime.ofInstant(Instant.parse("2026-12-31T00:00:00Z"), ZONE)
    }
}
