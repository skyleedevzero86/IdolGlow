package com.sleekydz86.idolglow.exchangerate.domain

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate

data class DisplayExchangeRate(
    val currency: String,
    val krwPerUnit: BigDecimal,
) {
    companion object {
        private val DISPLAY_CURRENCIES = listOf("USD", "JPY", "CNY")
        private val CUR_UNIT_PATTERN = Regex("^([A-Z]{3})(?:\\((\\d+)\\))?$")
        private val DECIMAL_PATTERN = Regex("^(\\d+|\\d{1,3}(,\\d{3})+)(\\.\\d+)?$")
        private val CURRENCY_ALIASES = mapOf("CNH" to "CNY")

        fun fromQuotes(quotes: List<ExchangeRateQuote>): List<DisplayExchangeRate> {
            val byCurrency = quotes.mapNotNull(::parse).distinctBy { it.currency }.associateBy { it.currency }
            return DISPLAY_CURRENCIES.mapNotNull { byCurrency[it] }
        }

        @Suppress("ReturnCount")
        private fun parse(quote: ExchangeRateQuote): DisplayExchangeRate? {
            val unitText = quote.curUnit.uppercase().filterNot { it.isWhitespace() }
            val match = CUR_UNIT_PATTERN.matchEntire(unitText) ?: return null
            val dealText = quote.dealBasR.trim()
            if (!DECIMAL_PATTERN.matches(dealText)) return null
            val units = match.groupValues[2].ifEmpty { "1" }.toBigDecimal()
            val deal = dealText.replace(",", "").toBigDecimal()
            if (units.signum() <= 0 || deal.signum() <= 0) return null
            val code = CURRENCY_ALIASES[match.groupValues[1]] ?: match.groupValues[1]
            return DisplayExchangeRate(code, deal.divide(units, MathContext.DECIMAL64))
        }
    }
}

data class DisplayExchangeRates(
    val baseDate: LocalDate?,
    val rates: List<DisplayExchangeRate>,
) {
    companion object {
        val EMPTY = DisplayExchangeRates(null, emptyList())
    }
}
