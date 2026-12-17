package com.sleekydz86.idolglow.exchangerate.domain

import java.time.LocalDate

data class DailyExchangeRates(
    val baseDate: LocalDate,
    val quotes: List<ExchangeRateQuote>,
)
