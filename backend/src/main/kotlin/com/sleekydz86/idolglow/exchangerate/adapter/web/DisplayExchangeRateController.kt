package com.sleekydz86.idolglow.exchangerate.adapter.web

import com.sleekydz86.idolglow.exchangerate.adapter.web.dto.DisplayExchangeRatesResponse
import com.sleekydz86.idolglow.exchangerate.application.DisplayExchangeRateService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "표시용 환율", description = "로그인 없이 쓰는 상품 가격 환산용 환율 API")
@RestController
@RequestMapping("/api/exchange-rates")
class DisplayExchangeRateController(
    private val displayExchangeRateService: DisplayExchangeRateService,
) {
    @Operation(
        summary = "표시용 환율 조회",
        description = "달러·엔·위안의 1단위당 원화와 기준일을 반환합니다. 환율을 받지 못하면 기준일 null 과 빈 목록을 반환합니다.",
    )
    @GetMapping("/display")
    fun display(): DisplayExchangeRatesResponse =
        DisplayExchangeRatesResponse.from(displayExchangeRateService.current())
}
