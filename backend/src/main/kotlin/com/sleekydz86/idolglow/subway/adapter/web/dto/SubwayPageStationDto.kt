package com.sleekydz86.idolglow.subway.adapter.web.dto

data class SubwayPageStationDto(
    val stationCd: String,
    val name: String,
    val frCode: String,
    val lineId: String,
    val lineName: String,
    val latitude: Double?,
    val longitude: Double?,
)
