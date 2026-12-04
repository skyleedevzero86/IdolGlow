package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("결제 이어하기와 예약 취소 잠금 순서 PostgreSQL")
class ReservationResumeCancelLockOrderPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Test
    @DisplayName("같은 예약을 이어하기와 취소가 동시에 잡아도 교착으로 실패하지 않는다")
    fun resumeAndCancelNeverDeadlock() {
        // given
        val pool = Executors.newFixedThreadPool(2)
        val deadlocks = mutableListOf<String>()

        // when
        repeat(ROUNDS) {
            val slot = fixture.persistOpenSlot()
            val userId = fixture.persistUser().id
            val reservationId = fixture.createReservation(userId, slot).id
            val start = CountDownLatch(1)
            val resume = CompletableFuture.supplyAsync({ afterStart(start) { resume(userId, slot) } }, pool)
            val cancel =
                CompletableFuture.supplyAsync(
                    { afterStart(start) { reservationCommandService.cancelReservationByUser(reservationId, userId) } },
                    pool,
                )
            start.countDown()
            listOfNotNull(resume.get(WAIT_SECONDS, TimeUnit.SECONDS), cancel.get(WAIT_SECONDS, TimeUnit.SECONDS))
                .filter(::isDeadlock)
                .forEach { deadlocks.add(it.toString()) }
        }
        pool.shutdownNow()

        // then
        assertThat(deadlocks).isEmpty()
    }

    private fun resume(
        userId: Long,
        slot: PostgresReservationFixture.OpenSlot,
    ) {
        reservationCommandService.createReservation(
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = userId,
                totalPrice = slot.totalPrice,
            ),
        )
    }

    private fun afterStart(
        start: CountDownLatch,
        action: () -> Unit,
    ): Throwable? {
        start.await()
        return runCatching(action).exceptionOrNull()
    }

    private fun isDeadlock(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.any { it.message?.contains("deadlock", ignoreCase = true) == true }

    companion object {
        private const val ROUNDS: Int = 40
        private const val WAIT_SECONDS: Long = 30
    }
}
