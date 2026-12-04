package com.sleekydz86.idolglow.eventinfo.adapter

import com.sleekydz86.idolglow.eventinfo.adapter.web.dto.FestivalEventResponse
import com.sleekydz86.idolglow.eventinfo.application.EventLocalizedTextService
import com.sleekydz86.idolglow.eventinfo.application.port.incoming.FestivalEventQueryUseCase
import com.sleekydz86.idolglow.eventinfo.domain.EventLocalizedText
import com.sleekydz86.idolglow.eventinfo.domain.EventTextLookup
import com.sleekydz86.idolglow.eventinfo.domain.FestivalEvent
import com.sleekydz86.idolglow.eventinfo.infrastructure.CultureInfoApiClient
import com.sleekydz86.idolglow.eventinfo.infrastructure.KopisPerformanceApiClient
import com.sleekydz86.idolglow.eventinfo.infrastructure.SeoulSjwPerformApiClient
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Component
class FestivalFeed(
    private val festivalEventQueryUseCase: FestivalEventQueryUseCase,
    private val seoulSjwPerformApiClient: SeoulSjwPerformApiClient,
    private val kopisPerformanceApiClient: KopisPerformanceApiClient,
    private val cultureInfoApiClient: CultureInfoApiClient,
    private val eventLocalizedTextService: EventLocalizedTextService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun festivals(
        date: String?,
        pageNo: Int,
        numOfRows: Int,
        requestedLocale: String?,
    ): List<FestivalEventResponse> {
        val yyyyMMdd = normalizeDate(date)
        val events =
            tourEvents(yyyyMMdd, pageNo, numOfRows) +
                sjwEvents(yyyyMMdd, pageNo, numOfRows) +
                kopisEvents(yyyyMMdd, pageNo, numOfRows) +
                cultureCalendarEvents(yyyyMMdd, pageNo, numOfRows)
        return localize(events.map(::toResponse), requestedLocale)
    }

    private fun tourEvents(
        yyyyMMdd: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> =
        festivalEventQueryUseCase.listByDate(
            eventStartDate = yyyyMMdd,
            eventEndDate = yyyyMMdd,
            pageNo = pageNo,
            numOfRows = numOfRows,
        )

    private fun sjwEvents(
        yyyyMMdd: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> =
        seoulSjwPerformApiClient
            .list(pageNo = pageNo, numOfRows = numOfRows)
            .filter { seoulSjwPerformApiClient.isEventActiveOnDate(it, yyyyMMdd) }

    private fun kopisEvents(
        yyyyMMdd: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> =
        kopisPerformanceApiClient.listPerformances(
            stDate = yyyyMMdd,
            edDate = yyyyMMdd,
            page = pageNo,
            rows = numOfRows,
            signguCode = SEOUL_SIGNGU_CODE,
            prfState = PERFORMING_STATE,
        )

    private fun cultureCalendarEvents(
        yyyyMMdd: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> {
        if (pageNo != 1) {
            return emptyList()
        }
        val result =
            cultureInfoApiClient.listEventsForCalendarDayWithCompleteness(yyyyMMdd, pageNo = 1, numOfRows = numOfRows)
        if (!result.complete) {
            log.warn(
                "문화정보 캘린더 일부 호출이 실패해 화면 목록에서 빠졌습니다. date={} returned={}",
                yyyyMMdd,
                result.events.size,
            )
        }
        return result.events
    }

    private fun localize(
        responses: List<FestivalEventResponse>,
        requestedLocale: String?,
    ): List<FestivalEventResponse> {
        if (requestedLocale == null) {
            return responses
        }
        val lookups = responses.map { EventTextLookup(it.source, it.contentId, it.title, it.synopsis) }
        return responses.zip(eventLocalizedTextService.resolve(lookups, requestedLocale), ::withResolvedText)
    }

    private fun withResolvedText(
        response: FestivalEventResponse,
        text: EventLocalizedText,
    ): FestivalEventResponse =
        response.copy(
            title = text.title,
            synopsis = text.synopsis,
            resolvedLocale = text.locale,
            translationOrigin = text.origin?.name,
        )

    private fun toResponse(event: FestivalEvent): FestivalEventResponse =
        FestivalEventResponse(
            contentId = event.contentId,
            title = event.title,
            address = event.address,
            eventStartDate = event.eventStartDate,
            eventEndDate = event.eventEndDate,
            thumbnailImageUrl = event.thumbnailImageUrl,
            imageUrl = event.imageUrl,
            mapX = event.mapX,
            mapY = event.mapY,
            phone = event.phone,
            detailUrl = event.detailUrl,
            category = event.category,
            synopsis = event.synopsis,
            source = event.source,
            cast = event.cast,
            runningTime = event.runningTime,
            age = event.age,
            bookingPlaces = event.bookingPlaces,
            introImageUrls = event.introImageUrls,
        )

    private fun normalizeDate(input: String?): String {
        if (input.isNullOrBlank()) {
            return LocalDate.now().format(DATE_FMT)
        }
        val normalized = input.trim().replace("-", "")
        require(YYYYMMDD.matches(normalized)) { "date는 yyyy-MM-dd 또는 yyyyMMdd 형식이어야 합니다." }
        return normalized
    }

    private companion object {
        const val SEOUL_SIGNGU_CODE = "11"
        const val PERFORMING_STATE = "02"
        val DATE_FMT: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
        val YYYYMMDD = Regex("^\\d{8}$")
    }
}
