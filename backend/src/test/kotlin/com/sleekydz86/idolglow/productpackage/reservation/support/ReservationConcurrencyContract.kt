package com.sleekydz86.idolglow.productpackage.reservation.support

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.ReservationCreatedResponse
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.support.PostgresReservationFixture.OpenSlot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.jdbc.core.JdbcTemplate
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

interface ReservationConcurrencyContract {
    val fixture: PostgresReservationFixture
    val service: ReservationCommandService
    val jdbc: JdbcTemplate

    @DisplayName("한 회원이 같은 시간대를 동시에 여러 번 요청해도 오류 없이 모두 같은 예약 한 건을 받는다")
    @ParameterizedTest(name = "정원 {0}")
    @ValueSource(ints = [1, 10])
    fun sameMemberGetsOneReservation(capacity: Int) {
        repeat(SAME_MEMBER_ROUNDS) {
            // given
            val slot = slotOf(capacity)
            val userId = fixture.persistUser().id

            // when
            val results = race(SAME_MEMBER_REQUESTS) { create(userId, slot) }

            // then
            assertEquals(emptyList<String>(), results.mapNotNull { it.exceptionOrNull()?.toString() })
            assertEquals(1, results.map { it.getOrThrow().id }.toSet().size)
            assertEquals(1, reservationCount(slot.slotId))
        }
    }

    @DisplayName("두 회원이 서로의 시간대로 동시에 옮겨도 교착으로 실패하지 않고 각자 새 시간대만 남는다")
    @Test
    fun membersSwapSlots() {
        repeat(SWAP_ROUNDS) {
            // given
            val first = slotOf(CAPACITY)
            val second = siblingOf(first)
            val (one, other) = fixture.persistUser().id to fixture.persistUser().id
            create(one, second)
            create(other, first)

            // when
            val results = race(2) { if (it == 0) create(one, first) else create(other, second) }

            // then
            assertEquals(emptyList<String>(), results.mapNotNull { it.exceptionOrNull()?.toString() })
            assertEquals(listOf(one), pendingUsers(first.slotId))
            assertEquals(listOf(other), pendingUsers(second.slotId))
        }
    }

    @DisplayName("예약한 회원이 취소하는 순간 다른 회원이 요청해도 성공이거나 이미 잡힘이고 교착은 없다")
    @Test
    fun cancelRacesWithOtherMember() {
        repeat(CANCEL_ROUNDS) {
            // given
            val slot = slotOf(1)
            val (holder, other) = fixture.persistUser().id to fixture.persistUser().id
            val held = create(holder, slot)

            // when
            val results =
                race(CANCEL_WORKERS) {
                    if (it == 0) service.cancelReservationByUser(held.id, holder) else create(other, slot)
                }

            // then
            assertEquals(null, results.first().exceptionOrNull()?.toString())
            assertEquals(emptySet<String>(), results.mapNotNull(::errorCodeOf).toSet() - "RESERVATION_SLOT_HELD")
        }
    }

    private fun errorCodeOf(result: Result<Any>): String? =
        result.exceptionOrNull()?.let { (it as? CustomException)?.getExceptionType()?.errorCode ?: it.toString() }

    private fun create(
        userId: Long,
        slot: OpenSlot,
    ): ReservationCreatedResponse =
        service.createReservation(
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = userId,
                totalPrice = slot.totalPrice,
            ),
        )

    private fun slotOf(capacity: Int): OpenSlot {
        val slot = fixture.persistOpenSlot()
        jdbc.update("update reservation_slots set capacity = ? where id = ?", capacity, slot.slotId)
        return slot
    }

    private fun siblingOf(slot: OpenSlot): OpenSlot {
        val siblingId =
            jdbc.queryForObject(
                "select min(id) from reservation_slots where product_id = ? and id <> ?",
                Long::class.java,
                slot.productId,
                slot.slotId,
            )!!
        jdbc.update("update reservation_slots set capacity = ? where id = ?", CAPACITY, siblingId)
        return slot.copy(slotId = siblingId)
    }

    private fun reservationCount(slotId: Long): Int =
        jdbc.queryForObject(
            "select count(*) from reservations where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        )!!

    private fun pendingUsers(slotId: Long): List<Long> =
        jdbc.queryForList(
            "select user_id from reservations where reservation_slot_id = ? and status = 'PENDING'",
            Long::class.java,
            slotId,
        )

    private fun <T> race(
        workers: Int,
        action: (Int) -> T,
    ): List<Result<T>> {
        val pool = Executors.newFixedThreadPool(workers)
        val barrier = CyclicBarrier(workers)
        val tasks =
            (0 until workers).map { index ->
                pool.submit(
                    Callable {
                        barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        runCatching { action(index) }
                    },
                )
            }
        return tasks.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    companion object {
        private const val CAPACITY = 10
        private const val SAME_MEMBER_ROUNDS = 5
        private const val SAME_MEMBER_REQUESTS = 60
        private const val SWAP_ROUNDS = 20
        private const val CANCEL_ROUNDS = 20
        private const val CANCEL_WORKERS = 4
        private const val WAIT_SECONDS = 60L
    }
}
