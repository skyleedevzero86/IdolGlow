package com.sleekydz86.idolglow.exchangerate.application

import com.sleekydz86.idolglow.exchangerate.application.port.out.ExchangeRateQueryPort
import com.sleekydz86.idolglow.exchangerate.domain.DailyExchangeRates
import com.sleekydz86.idolglow.exchangerate.domain.ExchangeRateQuote
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.ZoneId

@Service
class ExchangeRateQueryService(
    private val exchangeRateQueryPort: ExchangeRateQueryPort,
) {
    fun getDailyRates(searchDate: LocalDate?): List<ExchangeRateQuote> =
        getLatestDailyRates(searchDate)?.quotes ?: emptyList()

    fun getLatestDailyRates(searchDate: LocalDate? = null): DailyExchangeRates? {
        var candidate = searchDate ?: LocalDate.now(KOREA_ZONE_ID)
        repeat(MAX_PREVIOUS_BUSINESS_DAY_RETRIES + 1) { attempt ->
            if (attempt > 0) {
                candidate = previousBusinessDay(candidate)
            }
            val quotes = exchangeRateQueryPort.fetchDailyRates(candidate)
            if (quotes.isNotEmpty()) {
                return DailyExchangeRates(candidate, quotes)
            }
        }
        return null
    }

    private fun previousBusinessDay(date: LocalDate): LocalDate {
        var candidate = date.minusDays(1)
        while (candidate.dayOfWeek.value >= 6) {
            candidate = candidate.minusDays(1)
        }
        return candidate
    }

    companion object {
        private val KOREA_ZONE_ID: ZoneId = ZoneId.of("Asia/Seoul")
        private const val MAX_PREVIOUS_BUSINESS_DAY_RETRIES = 7
    }
}
