package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@DisplayName("상품 허용 인원 예약 MySQL")
class ProductCapacityReservationMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Test
    @DisplayName("C8 허용 10 칸에 40명이 동시에 1명씩 요청해도 MySQL 에서 정확히 10명만 잡힌다")
    fun concurrentRequestsNeverExceedCapacity() {
        // given
        val slot = capacitySlot(capacity = CAPACITY, perMemberLimit = 1)
        val users = (1..REQUESTS).map { fixture.persistUser().id }
        val failures = ConcurrentLinkedQueue<String>()

        // when
        val success = runConcurrently(users) { userId -> create(userId, slot, 1) }
        failures.addAll(success.second)

        // then
        assertThat(success.first).isEqualTo(CAPACITY)
        assertThat(occupied(slot.slotId)).isEqualTo(CAPACITY)
        assertThat(failures.toSet()).containsExactly("CAPACITY_EXCEEDED")
    }

    private fun runConcurrently(
        userIds: List<Long>,
        action: (Long) -> Unit,
    ): Pair<Int, List<String>> {
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val done = CountDownLatch(userIds.size)
        val success = AtomicInteger()
        val failures = ConcurrentLinkedQueue<String>()
        userIds.forEach { userId ->
            pool.submit {
                start.await()
                runCatching { action(userId) }
                    .onSuccess { success.incrementAndGet() }
                    .onFailure { failures.add(errorCodeOf(it)) }
                done.countDown()
            }
        }
        start.countDown()
        assertThat(done.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()
        pool.shutdownNow()
        return success.get() to failures.toList()
    }

    private fun errorCodeOf(error: Throwable): String =
        (error as? CustomException)?.getExceptionType()?.errorCode ?: error.toString()

    private fun capacitySlot(
        capacity: Int,
        perMemberLimit: Int,
    ): PostgresReservationFixture.OpenSlot {
        val slot = fixture.persistOpenSlot()
        jdbcTemplate.update("update reservation_slots set capacity = ? where id = ?", capacity, slot.slotId)
        jdbcTemplate.update("update products set per_member_limit = ? where id = ?", perMemberLimit, slot.productId)
        return slot
    }

    private fun create(
        userId: Long,
        slot: PostgresReservationFixture.OpenSlot,
        quantity: Int,
    ) {
        reservationCommandService.createReservation(
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = userId,
                totalPrice = slot.totalPrice.multiply(BigDecimal(quantity)),
                quantity = quantity,
            ),
        )
    }

    private fun occupied(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select coalesce(sum(quantity), 0) from reservations where reservation_slot_id = ? " +
                "and (status = 'BOOKED' or (status = 'PENDING' and expires_at > ?))",
            Int::class.java,
            slotId,
            LocalDateTime.now(),
        )!!

    companion object {
        private const val CAPACITY: Int = 10
        private const val REQUESTS: Int = 40
        private const val THREADS: Int = 16
        private const val WAIT_SECONDS: Long = 60
    }
}
