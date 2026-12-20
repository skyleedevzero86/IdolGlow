package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@DisplayName("쿠폰 발급 단계별 부하")
class CouponIssueLoadPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var couponIssueService: CouponIssueService

    private lateinit var seed: CouponSeed
    private val log = LoggerFactory.getLogger(javaClass)

    @BeforeEach
    fun setUp() {
        seed = CouponSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("요청 수의 절반만큼 있는 쿠폰에 서로 다른 회원이 동시에 받으면 정확히 그만큼만 나가고 나머지는 소진이다")
    @ParameterizedTest(name = "요청 {0}건")
    @ValueSource(ints = [100, 300, 1000])
    fun staged(requests: Int) {
        // given
        val limit = requests / 2
        val coupon = seed.coupon(totalLimit = limit)
        val members = seed.users(requests)

        // when
        val outcome = claimAll(coupon, members)

        // then
        assertEquals(limit, outcome.issued)
        assertEquals(mapOf("COUPON_SOLD_OUT" to requests - limit), outcome.errors)
        assertEquals(limit, seed.count("select issued_count from coupons where id = ?", coupon))
        assertEquals(limit, seed.count("select count(distinct user_id) from user_coupons where coupon_id = ?", coupon))
        val sorted = outcome.latencies.sorted()
        log.info(
            "쿠폰 발급 부하 요청={} 스레드={} 발급={} 소진={} 전체ms={} p50ms={} p95ms={} 최대ms={}",
            requests,
            THREADS,
            outcome.issued,
            requests - limit,
            outcome.elapsedMillis,
            sorted[sorted.size / 2],
            sorted[(sorted.size * P95) / PERCENT],
            sorted.last(),
        )
    }

    private fun claimAll(
        coupon: Long,
        members: List<Long>,
    ): LoadOutcome {
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val done = CountDownLatch(members.size)
        val errors = ConcurrentHashMap<String, Int>()
        val latencies = ConcurrentLinkedQueue<Long>()
        val issued = AtomicInteger()
        members.forEach { member ->
            pool.submit {
                start.await()
                val began = System.nanoTime()
                try {
                    couponIssueService.claim(coupon, member)
                    issued.incrementAndGet()
                } catch (error: CustomException) {
                    errors.merge(error.getExceptionType().errorCode, 1, Int::plus)
                } catch (error: IllegalStateException) {
                    errors.merge(error.javaClass.simpleName, 1, Int::plus)
                } finally {
                    latencies.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began))
                    done.countDown()
                }
            }
        }
        val began = System.nanoTime()
        start.countDown()
        assertTrue(done.await(WAIT_SECONDS, TimeUnit.SECONDS))
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began)
        pool.shutdown()
        return LoadOutcome(issued.get(), errors.toMap(), latencies.toList(), elapsed)
    }

    private data class LoadOutcome(
        val issued: Int,
        val errors: Map<String, Int>,
        val latencies: List<Long>,
        val elapsedMillis: Long,
    )

    companion object {
        private const val THREADS = 64
        private const val WAIT_SECONDS = 180L
        private const val P95 = 95
        private const val PERCENT = 100
    }
}
