package com.sleekydz86.idolglow.exchangerate.application

import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRate
import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRates
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.locks.ReentrantLock

@Service
class DisplayExchangeRateService(
    private val exchangeRateQueryService: ExchangeRateQueryService,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    private val log = LoggerFactory.getLogger(javaClass)
    private val refreshLock = ReentrantLock()

    @Volatile
    private var snapshot: Snapshot? = null

    @Volatile
    private var lastFailureAt: Instant? = null

    fun current(): DisplayExchangeRates {
        val now = clock.instant()
        val today = LocalDate.now(clock.withZone(IdolGlowDateTimes.ZONE))
        if (needsRefresh(now, today)) {
            refreshIfFree(now, today)
        }
        return usable(today)
    }

    private fun refreshIfFree(
        now: Instant,
        today: LocalDate,
    ) {
        if (!refreshLock.tryLock()) return
        try {
            if (needsRefresh(now, today)) {
                refresh(now)
            }
        } finally {
            refreshLock.unlock()
        }
    }

    private fun needsRefresh(
        now: Instant,
        today: LocalDate,
    ): Boolean {
        val failedAt = lastFailureAt
        val cached = snapshot
        return when {
            failedAt != null && now < failedAt.plus(FAILURE_PAUSE) -> false
            cached == null -> true
            cached.rates.baseDate == today -> false
            else -> now >= cached.fetchedAt.plus(PAST_DATE_RECHECK)
        }
    }

    private fun refresh(now: Instant) {
        val fetched = fetchRates()
        if (fetched == null) {
            lastFailureAt = now
            log.warn("표시용 환율을 받지 못해 {}분 동안 다시 부르지 않습니다.", FAILURE_PAUSE.toMinutes())
            return
        }
        snapshot = Snapshot(fetched, now)
        lastFailureAt = null
    }

    @Suppress("TooGenericExceptionCaught")
    private fun fetchRates(): DisplayExchangeRates? =
        try {
            val daily = exchangeRateQueryService.getLatestDailyRates()
            val rates = daily?.let { DisplayExchangeRate.fromQuotes(it.quotes) }.orEmpty()
            if (daily == null || rates.isEmpty()) null else DisplayExchangeRates(daily.baseDate, rates)
        } catch (e: Exception) {
            log.warn("표시용 환율 조회 중 오류가 났습니다.", e)
            null
        }

    private fun usable(today: LocalDate): DisplayExchangeRates {
        val rates = snapshot?.rates
        val baseDate = rates?.baseDate
        val tooOld = baseDate == null || baseDate.isBefore(today.minusDays(MAX_BASE_DATE_AGE_DAYS))
        return if (rates == null || tooOld) DisplayExchangeRates.EMPTY else rates
    }

    private data class Snapshot(
        val rates: DisplayExchangeRates,
        val fetchedAt: Instant,
    )

    companion object {
        private val FAILURE_PAUSE: Duration = Duration.ofMinutes(30)
        private val PAST_DATE_RECHECK: Duration = Duration.ofHours(1)
        private const val MAX_BASE_DATE_AGE_DAYS = 7L
    }
}
