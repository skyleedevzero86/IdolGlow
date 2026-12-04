package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.ReservationCreatedResponse
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource

@DisplayName("상품 허용 인원 예약 PostgreSQL")
class ProductCapacityReservationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var dataSource: DataSource

    @Test
    @DisplayName("C5 허용 3 칸에 2명·1명이 잡으면 다음 1명은 CAPACITY_EXCEEDED 이고 차지한 수는 3 이다")
    fun fillsUpToCapacity() {
        // given
        val slot = capacitySlot(capacity = 3, perMemberLimit = 3)
        create(fixture.persistUser().id, slot, 2)
        create(fixture.persistUser().id, slot, 1)

        // when
        val error = assertThrows(CustomException::class.java) { create(fixture.persistUser().id, slot, 1) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("CAPACITY_EXCEEDED")
        assertThat(occupied(slot.slotId)).isEqualTo(3)
    }

    @Test
    @DisplayName("C5 남은 수 1 칸에 2명을 요청하면 CAPACITY_EXCEEDED 이고 예약이 생기지 않는다")
    fun rejectsQuantityOverRemaining() {
        // given
        val slot = capacitySlot(capacity = 3, perMemberLimit = 3)
        create(fixture.persistUser().id, slot, 2)

        // when
        val error = assertThrows(CustomException::class.java) { create(fixture.persistUser().id, slot, 2) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("CAPACITY_EXCEEDED")
        assertThat(reservationCount(slot.slotId)).isEqualTo(1)
    }

    @Test
    @DisplayName("C7 확정 2명이 있는 회원이 1인 최대 2 칸에 1명을 더 요청하면 CAPACITY_MEMBER_LIMIT 이다")
    fun rejectsOverMemberLimit() {
        // given
        val slot = capacitySlot(capacity = 5, perMemberLimit = 2)
        val user = fixture.persistUser()
        val first = create(user.id, slot, 2)
        jdbcTemplate.update("update reservations set status = 'BOOKED' where id = ?", first.id)

        // when
        val error = assertThrows(CustomException::class.java) { create(user.id, slot, 1) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("CAPACITY_MEMBER_LIMIT")
        assertThat(reservationCount(slot.slotId)).isEqualTo(1)
    }

    @ParameterizedTest(name = "요청 수 {0}")
    @ValueSource(ints = [0, 3])
    @DisplayName("C3 요청 수가 0 이거나 1인 최대 2 를 넘으면 CAPACITY_QUANTITY_INVALID 이다")
    fun rejectsInvalidQuantity(quantity: Int) {
        // given
        val slot = capacitySlot(capacity = 5, perMemberLimit = 2)

        // when
        val error = assertThrows(CustomException::class.java) { create(fixture.persistUser().id, slot, quantity) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("CAPACITY_QUANTITY_INVALID")
        assertThat(reservationCount(slot.slotId)).isZero()
    }

    @Test
    @DisplayName("만료 시각이 지난 결제 대기 예약은 정리 전이라도 세지 않는다")
    fun expiredPendingIsNotCounted() {
        // given
        val slot = capacitySlot(capacity = 2, perMemberLimit = 2)
        val stale = create(fixture.persistUser().id, slot, 2)
        jdbcTemplate.update(
            "update reservations set expires_at = ? where id = ?",
            LocalDateTime.now().minusMinutes(1),
            stale.id,
        )

        // when
        val fresh = create(fixture.persistUser().id, slot, 2)

        // then
        assertThat(fresh.status.name).isEqualTo("PENDING")
        assertThat(occupied(slot.slotId)).isEqualTo(2)
    }

    @Test
    @DisplayName("C9 금액은 한 사람 금액 × 요청 수이고, 한 사람 금액만 보내면 거절한다")
    fun priceIsUnitTimesQuantity() {
        // given
        val slot = capacitySlot(capacity = 3, perMemberLimit = 3)
        val user = fixture.persistUser()

        // when
        val wrong =
            assertThrows(IllegalArgumentException::class.java) { create(user.id, slot, 2, slot.totalPrice) }
        val created = create(user.id, slot, 2)

        // then
        assertThat(wrong.message).contains("총금액이 일치하지 않습니다")
        assertThat(created.payment.amount).isEqualByComparingTo(slot.totalPrice.multiply(BigDecimal(2)))
        assertThat(quantityOf(created.id)).isEqualTo(2)
    }

    @Test
    @DisplayName("C15 같은 칸·같은 수는 이어받고, 수가 다르면 앞 예약을 정리하고 같은 만료 시각으로 새로 만든다")
    fun resumeOnMultiSlot() {
        // given
        val slot = capacitySlot(capacity = 3, perMemberLimit = 3)
        val user = fixture.persistUser()
        val first = create(user.id, slot, 2)

        // when
        val same = create(user.id, slot, 2)
        val changed = create(user.id, slot, 3)

        // then
        assertThat(same.id).isEqualTo(first.id)
        assertThat(same.resumed).isTrue()
        assertThat(changed.id).isNotEqualTo(first.id)
        assertThat(changed.resumed).isTrue()
        assertThat(changed.expiresAt?.withNano(0)).isEqualTo(first.expiresAt?.withNano(0))
        assertThat(statusOf(first.id)).isEqualTo("CANCELED")
        assertThat(occupied(slot.slotId)).isEqualTo(3)
    }

    @Test
    @DisplayName("C6 꽉 찬 칸은 다른 트랜잭션이 칸을 잠그고 있어도 기다리지 않고 CAPACITY_EXCEEDED 로 거절한다")
    fun fullSlotIsRejectedWithoutWaiting() {
        // given
        val slot = capacitySlot(capacity = 2, perMemberLimit = 2)
        create(fixture.persistUser().id, slot, 2)
        val latecomer = fixture.persistUser()
        dataSource.connection.use { locker ->
            locker.autoCommit = false
            locker.prepareStatement("select id from reservation_slots where id = ? for update").use {
                it.setLong(1, slot.slotId)
                it.executeQuery().close()
            }

            // when
            val startedAt = System.nanoTime()
            val error = runCatching { create(latecomer.id, slot, 1) }.exceptionOrNull()
            val elapsedMillis = (System.nanoTime() - startedAt) / NANOS_PER_MILLI
            locker.rollback()

            // then
            assertThat((error as CustomException).getExceptionType().errorCode).isEqualTo("CAPACITY_EXCEEDED")
            assertThat(elapsedMillis).isLessThan(NO_WAIT_LIMIT_MILLIS)
        }
    }

    @Test
    @DisplayName("C8 허용 10 칸에 40명이 동시에 1명씩 요청하면 정확히 10명만 잡히고 나머지는 CAPACITY_EXCEEDED 다")
    fun concurrentRequestsNeverExceedCapacity() {
        // given
        val slot = capacitySlot(capacity = CAPACITY, perMemberLimit = 1)
        val users = (1..REQUESTS).map { fixture.persistUser().id }
        val pool = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val done = CountDownLatch(REQUESTS)
        val success = AtomicInteger()
        val failures = ConcurrentLinkedQueue<String>()

        // when
        users.forEach { userId ->
            pool.submit {
                start.await()
                runCatching { create(userId, slot, 1) }
                    .onSuccess { success.incrementAndGet() }
                    .onFailure { failures.add(errorCodeOf(it)) }
                done.countDown()
            }
        }
        start.countDown()
        val finished = done.await(WAIT_SECONDS, TimeUnit.SECONDS)
        pool.shutdownNow()

        // then
        assertThat(finished).isTrue()
        assertThat(success.get()).isEqualTo(CAPACITY)
        assertThat(occupied(slot.slotId)).isEqualTo(CAPACITY)
        assertThat(failures).hasSize(REQUESTS - CAPACITY)
        assertThat(failures.toSet()).containsExactly("CAPACITY_EXCEEDED")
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
        totalPrice: BigDecimal = slot.totalPrice.multiply(BigDecimal(quantity)),
    ): ReservationCreatedResponse =
        reservationCommandService.createReservation(
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = userId,
                totalPrice = totalPrice,
                quantity = quantity,
            ),
        )

    private fun occupied(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select coalesce(sum(quantity), 0) from reservations where reservation_slot_id = ? " +
                "and (status = 'BOOKED' or (status = 'PENDING' and expires_at > ?))",
            Int::class.java,
            slotId,
            LocalDateTime.now(),
        )!!

    private fun reservationCount(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservations where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        )!!

    private fun quantityOf(reservationId: Long): Int =
        jdbcTemplate.queryForObject("select quantity from reservations where id = ?", Int::class.java, reservationId)!!

    private fun statusOf(reservationId: Long): String =
        jdbcTemplate.queryForObject("select status from reservations where id = ?", String::class.java, reservationId)!!

    companion object {
        private const val CAPACITY: Int = 10
        private const val REQUESTS: Int = 40
        private const val THREADS: Int = 16
        private const val WAIT_SECONDS: Long = 60
        private const val NO_WAIT_LIMIT_MILLIS: Long = 1_000
        private const val NANOS_PER_MILLI: Long = 1_000_000
    }
}
