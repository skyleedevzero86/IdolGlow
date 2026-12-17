package com.sleekydz86.idolglow.exchangerate.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.exchangerate.application.port.out.ExchangeRateQueryPort
import com.sleekydz86.idolglow.exchangerate.domain.ExchangeRateQuote
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.LocalDate

@DisplayName("환율 조회의 외부 호출 구간")
class ExchangeRateQueryTransactionPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var exchangeRateQueryService: ExchangeRateQueryService

    @MockkBean private lateinit var exchangeRateQueryPort: ExchangeRateQueryPort

    @DisplayName("외부 환율 호출은 DB 트랜잭션 밖에서 한다")
    @Test
    fun callsExternalPortOutsideTransaction() {
        // given
        val observed = mutableListOf<Boolean>()
        every { exchangeRateQueryPort.fetchDailyRates(any()) } answers
            {
                observed += TransactionSynchronizationManager.isActualTransactionActive()
                listOf(ExchangeRateQuote("USD", "미국 달러", "1", "1", "1400", "1400"))
            }

        // when
        exchangeRateQueryService.getLatestDailyRates(LocalDate.of(2026, 12, 17))
        exchangeRateQueryService.getDailyRates(LocalDate.of(2026, 12, 17))

        // then
        assertEquals(listOf(false, false), observed)
    }
}
