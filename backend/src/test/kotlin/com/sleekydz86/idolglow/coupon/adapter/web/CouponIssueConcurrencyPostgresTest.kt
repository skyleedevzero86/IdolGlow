package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@DisplayName("쿠폰 동시 발급")
class CouponIssueConcurrencyPostgresTest : PostgresIntegrationTest() {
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

    @DisplayName("100장 쿠폰에 서로 다른 회원 1,000명이 동시에 받으면 정확히 100장만 나가고 나머지는 COUPON_SOLD_OUT 이다")
    @Test
    fun hundredOfThousandConcurrentClaims() {
        // given
        val coupon = seed.coupon(totalLimit = LIMIT)
        val members = seed.users(REQUESTS)

        // when
        val outcome = claimConcurrently(members.map { coupon to it })

        // then
        assertEquals(LIMIT, outcome.success.get())
        assertEquals(mapOf("COUPON_SOLD_OUT" to REQUESTS - LIMIT), outcome.errors.toMap())
        assertEquals(LIMIT, seed.count("select issued_count from coupons where id = ?", coupon))
        assertEquals(LIMIT, seed.count("select count(*) from user_coupons where coupon_id = ?", coupon))
        assertEquals(LIMIT, seed.count("select count(distinct user_id) from user_coupons where coupon_id = ?", coupon))
        assertEquals(LIMIT, seed.count("select count(*) from coupon_histories where event_type = 'ISSUED'"))
        log.info("쿠폰 동시 발급 측정 요청={} 발급={} 걸린시간ms={}", REQUESTS, LIMIT, outcome.elapsedMillis)
    }

    @DisplayName("회원당 1장 쿠폰을 같은 회원이 동시에 20번 받으면 1장만 나가고 나머지는 COUPON_ISSUE_LIMIT 이다")
    @Test
    fun sameMemberOnlyOnce() {
        // given
        val coupon = seed.coupon(totalLimit = LIMIT)
        val member = seed.user()

        // when
        val outcome = claimConcurrently(List(SAME_MEMBER_REQUESTS) { coupon to member })

        // then
        assertEquals(1, outcome.success.get())
        assertEquals(mapOf("COUPON_ISSUE_LIMIT" to SAME_MEMBER_REQUESTS - 1), outcome.errors.toMap())
        assertEquals(
            1,
            seed.count("select count(*) from user_coupons where coupon_id = ? and user_id = ?", coupon, member),
        )
        assertEquals(1, seed.count("select issued_count from coupons where id = ?", coupon))
    }

    @DisplayName("회원당 3장 쿠폰을 같은 회원이 동시에 20번 받으면 회차 1·2·3 으로 3장만 나간다")
    @Test
    fun sameMemberUpToLimitWithSequence() {
        // given
        val coupon = seed.coupon(perUserLimit = PER_USER, totalLimit = LIMIT)
        val member = seed.user()

        // when
        val outcome = claimConcurrently(List(SAME_MEMBER_REQUESTS) { coupon to member })

        // then
        assertEquals(PER_USER, outcome.success.get())
        val sequences =
            jdbcTemplate.queryForList(
                "select issue_seq from user_coupons where coupon_id = ? and user_id = ? order by issue_seq",
                Int::class.java,
                coupon,
                member,
            )
        assertEquals(listOf(1, 2, 3), sequences)
    }

    private fun claimConcurrently(requests: List<Pair<Long, Long>>): ClaimOutcome {
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val done = CountDownLatch(requests.size)
        val outcome = ClaimOutcome()
        requests.forEach { (coupon, member) ->
            pool.submit {
                start.await()
                try {
                    couponIssueService.claim(coupon, member)
                    outcome.success.incrementAndGet()
                } catch (error: CustomException) {
                    outcome.errors.merge(error.getExceptionType().errorCode, 1, Int::plus)
                } catch (error: RuntimeException) {
                    outcome.errors.merge(error.javaClass.simpleName, 1, Int::plus)
                } finally {
                    done.countDown()
                }
            }
        }
        val began = System.nanoTime()
        start.countDown()
        assertTrue(done.await(WAIT_SECONDS, TimeUnit.SECONDS))
        outcome.elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began)
        pool.shutdown()
        return outcome
    }

    private class ClaimOutcome {
        val success = AtomicInteger()
        val errors = ConcurrentHashMap<String, Int>()
        var elapsedMillis = 0L
    }

    companion object {
        private const val LIMIT = 100
        private const val REQUESTS = 1000
        private const val SAME_MEMBER_REQUESTS = 20
        private const val PER_USER = 3
        private const val THREADS = 64
        private const val WAIT_SECONDS = 120L
    }
}
