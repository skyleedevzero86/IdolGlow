package com.sleekydz86.idolglow.exchangerate.application

import com.sleekydz86.idolglow.exchangerate.domain.DailyExchangeRates
import com.sleekydz86.idolglow.exchangerate.domain.DisplayExchangeRates
import com.sleekydz86.idolglow.exchangerate.domain.ExchangeRateQuote
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("표시용 환율 다시 쓰기")
class DisplayExchangeRateServiceTest {
    private val queryService = mockk<ExchangeRateQueryService>()
    private val clock = MutableClock(Instant.parse("2026-12-17T03:00:00Z"))
    private val service = newService(clock)
    private val today = LocalDate.of(2026, 12, 17)

    @DisplayName("오늘 기준일 환율은 같은 날 다시 조회해도 외부 호출이 늘지 않는다")
    @Test
    fun reusesTodayRatesDuringTheDay() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today)
        service.current()

        // when
        clock.advance(Duration.ofHours(8))
        val result = service.current()

        // then
        assertEquals(listOf("USD", "JPY"), result.rates.map { it.currency })
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("날짜가 바뀌면 오늘 기준일 환율도 다시 가져온다")
    @Test
    fun refetchesAfterDateChanges() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today)
        service.current()

        // when
        clock.advance(Duration.ofHours(24))
        service.current()

        // then
        verify(exactly = 2) { queryService.getLatestDailyRates() }
    }

    @DisplayName("오늘 날짜는 한국 시간으로 센다")
    @Test
    fun countsTodayInKoreanTime() {
        // given
        val lateUtc = MutableClock(Instant.parse("2026-12-17T16:00:00Z"))
        val koreanService = newService(lateUtc)
        every { queryService.getLatestDailyRates() } returns daily(LocalDate.of(2026, 12, 18))
        koreanService.current()

        // when
        lateUtc.advance(Duration.ofHours(7))
        koreanService.current()

        // then
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("이전 기준일 환율은 59분 안에는 다시 가져오지 않는다")
    @Test
    fun reusesPastDateRatesWithinAnHour() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(1))
        service.current()

        // when
        clock.advance(Duration.ofMinutes(59))
        service.current()

        // then
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("이전 기준일 환율은 61분이 지나면 다시 가져온다")
    @Test
    fun refetchesPastDateRatesAfterAnHour() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(1))
        service.current()

        // when
        clock.advance(Duration.ofMinutes(61))
        service.current()

        // then
        verify(exactly = 2) { queryService.getLatestDailyRates() }
    }

    @DisplayName("가져오기에 실패하면 29분 안에는 다시 부르지 않고 빈 목록을 준다")
    @Test
    fun pausesAfterFailure() {
        // given
        every { queryService.getLatestDailyRates() } returns null
        service.current()

        // when
        clock.advance(Duration.ofMinutes(29))
        val result = service.current()

        // then
        assertEquals(DisplayExchangeRates.EMPTY, result)
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("가져오기에 실패하고 31분이 지나면 다시 부른다")
    @Test
    fun retriesAfterFailurePause() {
        // given
        every { queryService.getLatestDailyRates() } returns null
        service.current()

        // when
        clock.advance(Duration.ofMinutes(31))
        service.current()

        // then
        verify(exactly = 2) { queryService.getLatestDailyRates() }
    }

    @DisplayName("다시 가져오기에 실패하면 직전에 성공한 환율을 쓴다")
    @Test
    fun keepsLastSuccessWhenRefetchFails() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(1))
        service.current()
        every { queryService.getLatestDailyRates() } returns null

        // when
        clock.advance(Duration.ofMinutes(61))
        val result = service.current()

        // then
        assertEquals(today.minusDays(1), result.baseDate)
        assertEquals(2, result.rates.size)
    }

    @DisplayName("조회 중 예외가 나도 빈 목록을 주고 30분 안에는 다시 부르지 않는다")
    @Test
    fun treatsExceptionAsFailure() {
        // given
        every { queryService.getLatestDailyRates() } throws IllegalStateException("연결 실패")

        // when
        val first = service.current()
        clock.advance(Duration.ofMinutes(10))
        val second = service.current()

        // then
        assertEquals(DisplayExchangeRates.EMPTY, first)
        assertEquals(DisplayExchangeRates.EMPTY, second)
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("표시할 통화가 하나도 없으면 실패로 본다")
    @Test
    fun treatsNoDisplayCurrencyAsFailure() {
        // given
        val onlyEuro = DailyExchangeRates(today, listOf(quote("EUR", "1600")))
        every { queryService.getLatestDailyRates() } returns onlyEuro

        // when
        val result = service.current()
        clock.advance(Duration.ofMinutes(10))
        service.current()

        // then
        assertEquals(DisplayExchangeRates.EMPTY, result)
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("기준일이 7일 전이면 쓰고 8일 전이면 쓰지 않는다")
    @Test
    fun dropsRatesOlderThanSevenDays() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(7))
        val sevenDaysOld = service.current()
        val other = newService(clock)
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(8))

        // when
        val eightDaysOld = other.current()

        // then
        assertEquals(today.minusDays(7), sevenDaysOld.baseDate)
        assertEquals(DisplayExchangeRates.EMPTY, eightDaysOld)
    }

    @DisplayName("동시에 여러 요청이 와도 외부 호출은 한 번이고 결과는 환율이거나 빈 목록이다")
    @Test
    fun fetchesOnceUnderConcurrentCalls() {
        // given
        every { queryService.getLatestDailyRates() } answers
            {
                Thread.sleep(200)
                daily(today)
            }
        val pool = Executors.newFixedThreadPool(THREADS)
        val ready = CountDownLatch(THREADS)
        val start = CountDownLatch(1)

        // when
        val futures =
            (1..THREADS).map {
                pool.submit<DisplayExchangeRates> {
                    ready.countDown()
                    start.await()
                    service.current()
                }
            }
        ready.await()
        start.countDown()
        val results = futures.map { it.get(10, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertTrue(results.any { it.rates.size == 2 })
        assertTrue(results.all { it == DisplayExchangeRates.EMPTY || it.rates.size == 2 })
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("처음 가져오는 중에 온 다른 요청은 기다리지 않고 빈 목록을 바로 받는다")
    @Test
    fun doesNotWaitForFirstFetch() {
        // given
        val fetching = CountDownLatch(1)
        val release = CountDownLatch(1)
        every { queryService.getLatestDailyRates() } answers
            {
                fetching.countDown()
                release.await(10, TimeUnit.SECONDS)
                daily(today)
            }
        val pool = Executors.newFixedThreadPool(2)
        val first = pool.submit<DisplayExchangeRates> { service.current() }
        fetching.await(5, TimeUnit.SECONDS)

        // when
        val second = pool.submit<DisplayExchangeRates> { service.current() }
        val secondResult = runCatching { second.get(2, TimeUnit.SECONDS) }
        release.countDown()
        val firstResult = first.get(10, TimeUnit.SECONDS)
        pool.shutdown()

        // then
        assertEquals(DisplayExchangeRates.EMPTY, secondResult.getOrNull())
        assertEquals(2, firstResult.rates.size)
        verify(exactly = 1) { queryService.getLatestDailyRates() }
    }

    @DisplayName("다시 가져오는 중에 온 다른 요청은 기다리지 않고 직전 환율을 바로 받는다")
    @Test
    fun doesNotWaitForRefetchAndGetsPreviousRates() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(1))
        service.current()
        clock.advance(Duration.ofMinutes(61))
        val fetching = CountDownLatch(1)
        val release = CountDownLatch(1)
        every { queryService.getLatestDailyRates() } answers
            {
                fetching.countDown()
                release.await(10, TimeUnit.SECONDS)
                daily(today)
            }
        val pool = Executors.newFixedThreadPool(2)
        val first = pool.submit<DisplayExchangeRates> { service.current() }
        fetching.await(5, TimeUnit.SECONDS)

        // when
        val second = pool.submit<DisplayExchangeRates> { service.current() }
        val secondResult = runCatching { second.get(2, TimeUnit.SECONDS) }
        release.countDown()
        first.get(10, TimeUnit.SECONDS)
        pool.shutdown()

        // then
        assertEquals(today.minusDays(1), secondResult.getOrNull()?.baseDate)
    }

    @DisplayName("직전에 성공한 환율도 기준일이 8일 넘게 지나면 쓰지 않는다")
    @Test
    fun dropsPreviousRatesOnceTheyBecomeTooOld() {
        // given
        every { queryService.getLatestDailyRates() } returns daily(today.minusDays(7))
        service.current()
        every { queryService.getLatestDailyRates() } returns null

        // when
        clock.advance(Duration.ofHours(24))
        val result = service.current()

        // then
        assertEquals(DisplayExchangeRates.EMPTY, result)
    }

    private fun newService(testClock: Clock): DisplayExchangeRateService =
        DisplayExchangeRateService(queryService).apply { clock = testClock }

    private fun daily(baseDate: LocalDate): DailyExchangeRates =
        DailyExchangeRates(baseDate, listOf(quote("USD", "1400"), quote("JPY(100)", "900")))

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

    private class MutableClock(
        private var instant: Instant,
        private val zone: ZoneId = ZoneOffset.UTC,
    ) : Clock() {
        fun advance(duration: Duration) {
            instant = instant.plus(duration)
        }

        override fun getZone(): ZoneId = zone

        override fun withZone(zone: ZoneId): Clock =
            object : Clock() {
                override fun getZone(): ZoneId = zone

                override fun withZone(zone: ZoneId): Clock = this@MutableClock.withZone(zone)

                override fun instant(): Instant = this@MutableClock.instant()
            }

        override fun instant(): Instant = instant
    }

    companion object {
        private const val THREADS = 8
    }
}
