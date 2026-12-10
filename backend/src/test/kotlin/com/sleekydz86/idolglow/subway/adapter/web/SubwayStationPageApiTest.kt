package com.sleekydz86.idolglow.subway.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUserArgumentResolver
import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.subway.application.SubwayQueryApplicationService
import com.sleekydz86.idolglow.subway.application.port.out.SubwayExternalStationSearchPort
import com.sleekydz86.idolglow.subway.application.port.out.SubwayLineCatalogPort
import com.sleekydz86.idolglow.subway.application.port.out.SubwayPageEnrichmentPort
import com.sleekydz86.idolglow.subway.application.port.out.SubwayStationLocationPort
import com.sleekydz86.idolglow.subway.application.port.out.SubwayStationOrderPort
import com.sleekydz86.idolglow.subway.domain.SubwayLine
import com.sleekydz86.idolglow.subway.domain.SubwayPageEnrichment
import com.sleekydz86.idolglow.subway.domain.SubwayStationLocation
import com.sleekydz86.idolglow.subway.domain.SubwayStationStop
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

@DisplayName("지하철 역 정보 응답의 역 좌표")
class SubwayStationPageApiTest {
    private val line = SubwayLine(id = "2", name = "2호선", colorHex = "#00A84D")
    private val stops =
        listOf(
            SubwayStationStop(code = "0222", name = "강남", frCode = "222"),
            SubwayStationStop(code = "0223", name = "좌표없는역", frCode = "223"),
            SubwayStationStop(code = "0224", name = "서초", frCode = "224"),
        )
    private val lineCatalogPort: SubwayLineCatalogPort = mockk { every { loadAllLines() } returns listOf(line) }
    private val stationOrderPort: SubwayStationOrderPort =
        mockk {
            every { orderedStops("2") } returns stops
            every { orderedStops("9") } returns emptyList()
        }
    private val enrichmentPort =
        SubwayPageEnrichmentPort { _, _, _, _ ->
            SubwayPageEnrichment(
                summaryTitle = "요약",
                summaryBullets = listOf("한 줄"),
                learnMoreLabel = "더 보기",
                learnMoreUrl = null,
                nearbyRadiusMeters = 500,
                nearbyCount = 0,
                nearbyLabel = "장소",
            )
        }
    private val locationPort =
        SubwayStationLocationPort { name ->
            if (name == "강남") SubwayStationLocation(latitude = 37.497958, longitude = 127.027539) else null
        }
    private val userIdResolver: AuthenticatedUserIdResolver = mockk { every { resolveRequired() } returns 7L }

    private val mockMvc: MockMvc =
        MockMvcBuilders
            .standaloneSetup(
                SubwayController(
                    SubwayQueryApplicationService(
                        lineCatalogPort,
                        stationOrderPort,
                        mockk<SubwayExternalStationSearchPort>(),
                        enrichmentPort,
                        locationPort,
                    ),
                    SubwayWebMapper(),
                ),
            ).setControllerAdvice(GlobalExceptionAdvice())
            .setCustomArgumentResolvers(LoginUserArgumentResolver(userIdResolver))
            .build()

    @DisplayName("R1 R2 좌표 자료에 있는 역은 station 에 위도와 경도를 숫자로 내려준다")
    @Test
    fun knownStationHasCoordinates() {
        // when
        val result = mockMvc.perform(get("/mypage/subway/lines/2/stations/0222/page"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.station.latitude").value(37.497958))
            .andExpect(jsonPath("$.station.longitude").value(127.027539))
    }

    @DisplayName("R3 R4 좌표 자료에 없는 역은 200 이고 위도와 경도가 둘 다 null 로 들어 있다")
    @Test
    fun unknownStationHasNullCoordinates() {
        // when
        val result = mockMvc.perform(get("/api/subway/lines/2/stations/0223/page"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.station.length()").value(7))
            .andExpect(jsonPath("$.station.latitude").value(null as Any?))
            .andExpect(jsonPath("$.station.longitude").value(null as Any?))
    }

    @DisplayName("R5 station 의 기존 다섯 필드와 앞뒤 역은 그대로다")
    @Test
    fun existingFieldsAreKept() {
        // when
        val result = mockMvc.perform(get("/mypage/subway/lines/2/stations/0222/page"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.station.stationCd").value("0222"))
            .andExpect(jsonPath("$.station.name").value("강남"))
            .andExpect(jsonPath("$.station.frCode").value("222"))
            .andExpect(jsonPath("$.station.lineId").value("2"))
            .andExpect(jsonPath("$.station.lineName").value("2호선"))
            .andExpect(jsonPath("$.prevStation.stationCd").value("0224"))
            .andExpect(jsonPath("$.nextStation.stationCd").value("0223"))
            .andExpect(jsonPath("$.summary.title").value("요약"))
            .andExpect(jsonPath("$.nearby.radiusMeters").value(500))
    }

    @DisplayName("A1 노선별 역 목록의 역에는 좌표 필드가 없다")
    @Test
    fun stationListHasNoCoordinates() {
        // when
        val result = mockMvc.perform(get("/mypage/subway/lines/2/stations"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[0].length()").value(5))
            .andExpect(jsonPath("$[0].latitude").doesNotExist())
    }

    @DisplayName("R6 없는 노선은 404")
    @Test
    fun unknownLineIsNotFound() {
        // when
        val result = mockMvc.perform(get("/mypage/subway/lines/7/stations/0222/page"))

        // then
        result.andExpect(status().isNotFound)
    }

    @DisplayName("R6 노선에 없는 역은 404")
    @Test
    fun stationOutsideLineIsNotFound() {
        // when
        val result = mockMvc.perform(get("/mypage/subway/lines/2/stations/9999/page"))

        // then
        result.andExpect(status().isNotFound)
    }
}
