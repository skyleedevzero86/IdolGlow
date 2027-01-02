package com.sleekydz86.idolglow.eventinfo.readswitch

import com.sleekydz86.idolglow.eventinfo.application.EventMetaDriftMonitor
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionReconciler
import com.sleekydz86.idolglow.eventinfo.application.EventMetaReadService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaStreamProperties
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchTxService
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaReadPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventReadRoutePort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventReadRouteExceptionType
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.QueryTimeoutException
import tools.jackson.databind.ObjectMapper

@DisplayName("파트너 공연 읽기 장애 대응과 감시")
class EventMetaReadFallbackTest {
    private val routes: EventReadRoutePort = mockk { every { currentSource() } returns EventReadSource.PROJECTION }
    private val masters: EventMasterPort = mockk { every { findByGlobalId("gid") } returns master() }
    private val reads: EventMetaReadPort = mockk()
    private val meters = SimpleMeterRegistry()
    private val service = EventMetaReadService(routes, masters, reads, meters)

    @DisplayName("조회용 데이터를 읽다가 실패하면 원본으로 응답하고 실패 지표를 올린다")
    @Test
    fun fallsBackWhenProjectionFails() {
        // given
        every { reads.find("gid") } throws QueryTimeoutException("조회 시간 초과")

        // when
        val view = service.find("gid")

        // then
        assertEquals("원본 공연", view?.title)
        assertEquals(1.0, counted(EventMetaReadService.FAILED))
    }

    @DisplayName("읽기 경로를 확인하지 못하면 원본으로 응답한다")
    @Test
    fun fallsBackWhenRouteFails() {
        // given
        every { routes.currentSource() } throws QueryTimeoutException("조회 시간 초과")

        // when
        val view = service.find("gid")

        // then
        assertEquals("원본 공연", view?.title)
        verify(exactly = 0) { reads.find(any()) }
    }

    @DisplayName("전환한 동안에만 뒤처진 공연 수를 재고 원본으로 읽는 동안에는 0 이다")
    @Test
    fun monitorsOnlyWhileSwitched() {
        // given
        every { reads.countBehind() } returns 7
        val monitor = EventMetaDriftMonitor(routes, reads, meters)

        // when
        monitor.check()
        val switched = behind()
        every { routes.currentSource() } returns EventReadSource.ORIGINAL
        monitor.check()

        // then
        assertEquals(7.0 to 0.0, switched to behind())
    }

    @DisplayName("변경 전달이 꺼져 있으면 대조하지 않고 전환을 막는다")
    @Test
    fun rejectsSwitchWithoutStream() {
        // given
        every { routes.findForUpdate() } returns null
        val reconciler: EventMetaProjectionReconciler = mockk()
        val switcher =
            EventReadSwitchTxService(routes, reconciler, EventMetaStreamProperties(), mockk(), ObjectMapper())

        // when
        val error = assertThrows<CustomException> { switcher.change(EventReadSource.PROJECTION, "전환") }

        // then
        assertEquals(EventReadRouteExceptionType.STREAM_DISABLED, error.getExceptionType())
        verify(exactly = 0) { reconciler.reconcile() }
        verify(exactly = 0) { routes.insert(any()) }
    }

    private fun counted(result: String): Double = meters.counter(EventMetaReadService.METRIC, "result", result).count()

    private fun behind(): Double = meters.get(EventMetaDriftMonitor.METRIC).gauge().value()

    private fun master(): EventMaster =
        EventMaster(
            globalId = "gid",
            title = "원본 공연",
            normalizedTitle = "원본공연",
            startDate = null,
            endDate = null,
            venue = null,
            normalizedVenue = null,
            status = EventMasterStatus.ACTIVE,
        )
}
