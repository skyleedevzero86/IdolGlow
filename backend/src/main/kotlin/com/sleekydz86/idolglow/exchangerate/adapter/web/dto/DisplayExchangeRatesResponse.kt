package com.sleekydz86.idolglow.exchangerate.adapter.web.dto

import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRate
import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRates
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDate

@Schema(description = "화면에서 상품 가격을 환산할 때 쓰는 환율 묶음")
data class DisplayExchangeRatesResponse(
    @field:Schema(description = "환율 기준일. 환율을 받지 못했으면 null")
    val baseDate: LocalDate?,
    @field:Schema(description = "달러·엔·위안 순서. 받지 못한 통화는 빠진다")
    val rates: List<DisplayExchangeRateResponse>,
) {
    companion object {
        fun from(domain: DisplayExchangeRates): DisplayExchangeRatesResponse =
            DisplayExchangeRatesResponse(
                baseDate = domain.baseDate,
                rates = domain.rates.map(DisplayExchangeRateResponse::from),
            )
    }
}

@Schema(description = "통화 1단위당 원화")
data class DisplayExchangeRateResponse(
    @field:Schema(description = "통화코드 (USD, JPY, CNY)")
    val currency: String,
    @field:Schema(description = "1단위당 원화. 엔은 1엔 기준")
    val krwPerUnit: BigDecimal,
) {
    companion object {
        fun from(domain: DisplayExchangeRate): DisplayExchangeRateResponse =
            DisplayExchangeRateResponse(currency = domain.currency, krwPerUnit = domain.krwPerUnit)
    }
}
