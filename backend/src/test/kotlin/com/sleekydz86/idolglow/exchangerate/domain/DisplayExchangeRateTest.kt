package com.sleekydz86.idolglow.exchangerate.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.math.BigDecimal

@DisplayName("표시용 환율 만들기")
class DisplayExchangeRateTest {
    @DisplayName("100엔 단위 값은 1엔당 원화로 바꾼다")
    @Test
    fun convertsHundredYenUnitToOneYen() {
        // given
        val quotes = listOf(quote("JPY(100)", "1,000.00"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(1, result.size)
        assertEquals("JPY", result[0].currency)
        assertEquals(0, BigDecimal("10").compareTo(result[0].krwPerUnit))
    }

    @DisplayName("괄호 단위가 없으면 1단위로 본다")
    @Test
    fun treatsMissingUnitAsOne() {
        // given
        val quotes = listOf(quote("USD", "1,480.6"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(0, BigDecimal("1480.6").compareTo(result[0].krwPerUnit))
    }

    @DisplayName("CNH 는 CNY 로 읽는다")
    @Test
    fun readsCnhAsCny() {
        // given
        val quotes = listOf(quote("CNH", "216.83"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(listOf("CNY"), result.map { it.currency })
        assertEquals(0, BigDecimal("216.83").compareTo(result[0].krwPerUnit))
    }

    @DisplayName("달러 엔 위안 순서로 돌려주고 다른 통화는 뺀다")
    @Test
    fun keepsOnlyDisplayCurrenciesInFixedOrder() {
        // given
        val quotes =
            listOf(
                quote("EUR", "1600"),
                quote("CNH", "200"),
                quote("JPY(100)", "900"),
                quote("USD", "1400"),
            )

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(listOf("USD", "JPY", "CNY"), result.map { it.currency })
    }

    @DisplayName("일부 통화만 있으면 있는 것만 돌려준다")
    @Test
    fun returnsOnlyAvailableCurrencies() {
        // given
        val quotes = listOf(quote("USD", "1400"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(listOf("USD"), result.map { it.currency })
    }

    @DisplayName("숫자가 아니거나 0 이하인 값은 뺀다")
    @Test
    fun dropsInvalidValues() {
        // given
        val quotes =
            listOf(
                quote("USD", "abc"),
                quote("JPY(100)", "0"),
                quote("CNH", "-1"),
            )

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertTrue(result.isEmpty())
    }

    @DisplayName("단위 수가 0 이면 뺀다")
    @Test
    fun dropsZeroUnit() {
        // given
        val quotes = listOf(quote("JPY(0)", "900"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertTrue(result.isEmpty())
    }

    @DisplayName("같은 통화가 둘이면 앞의 것을 쓴다")
    @Test
    fun keepsFirstWhenCurrencyRepeats() {
        // given
        val quotes = listOf(quote("USD", "1400"), quote("USD", "1500"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(1, result.size)
        assertEquals(0, BigDecimal("1400").compareTo(result[0].krwPerUnit))
    }

    @DisplayName("지수 표기 같은 낯선 숫자 모양은 뺀다")
    @Test
    fun dropsExponentNotation() {
        // given
        val quotes = listOf(quote("USD", "1E3"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertTrue(result.isEmpty())
    }

    @DisplayName("천 단위 쉼표 모양이 아닌 값은 뺀다")
    @Test
    fun dropsMalformedThousandsSeparators() {
        // given
        val quotes =
            listOf(
                quote("USD", "1,4,00"),
                quote("JPY(100)", "1400,5"),
                quote("CNH", ",200"),
            )

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertTrue(result.isEmpty())
    }

    @DisplayName("CNH 와 CNY 가 함께 오면 앞의 것을 쓴다")
    @Test
    fun keepsFirstOfCnhAndCny() {
        // given
        val quotes = listOf(quote("CNH", "200"), quote("CNY", "201"))

        // when
        val result = DisplayExchangeRate.fromQuotes(quotes)

        // then
        assertEquals(1, result.size)
        assertEquals(0, BigDecimal("200").compareTo(result[0].krwPerUnit))
    }

    private fun quote(
        curUnit: String,
        dealBasR: String,
    ): ExchangeRateQuote =
        ExchangeRateQuote(
            curUnit = curUnit,
            curNm = curUnit,
            ttb = dealBasR,
            tts = dealBasR,
            dealBasR = dealBasR,
            bkpr = dealBasR,
        )
}
