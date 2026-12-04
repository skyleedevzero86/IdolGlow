package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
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
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("결제를 끝내지 않은 내 예약 이어받기 PostgreSQL")
class ReservationResumeOwnHoldPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var reservationSlotQueryService: ReservationSlotQueryService

    @Test
    @DisplayName("H1·H2 같은 회원이 같은 칸을 다시 고르면 같은 예약·결제·만료 시각을 이어받는다")
    fun sameMemberResumesSameReservation() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)

        // when
        val second = fixture.createReservation(user.id, slot)

        // then
        assertThat(second.id).isEqualTo(first.id)
        assertThat(second.resumed).isTrue()
        assertThat(second.previousTotalPrice).isNull()
        assertThat(second.payment.orderId).isEqualTo(first.payment.orderId)
        assertThat(micros(second.expiresAt)).isEqualTo(micros(first.expiresAt))
        assertThat(reservationCount(slot.slotId)).isEqualTo(1)
        assertThat(first.resumed).isFalse()
    }

    @ParameterizedTest(name = "금액 차이 {0}")
    @ValueSource(ints = [3000, -3000])
    @DisplayName("H3·H4 금액이 바뀌면 앞 예약을 정리하고 지금 금액·새 주문번호·같은 만료 시각으로 새로 만든다")
    fun priceChangeCreatesNewReservationKeepingExpiry(delta: Int) {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal("30000"))
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)
        val newPrice = slot.totalPrice.add(BigDecimal(delta))
        jdbcTemplate.update("update products set base_price = ? where id = ?", newPrice, slot.productId)

        // when
        val second = create(user.id, slot.productId, slot.slotId, newPrice)

        // then
        assertThat(second.id).isNotEqualTo(first.id)
        assertThat(second.resumed).isTrue()
        assertThat(second.previousTotalPrice).isEqualByComparingTo(slot.totalPrice)
        assertThat(second.payment.amount).isEqualByComparingTo(newPrice)
        assertThat(second.payment.orderId).isNotEqualTo(first.payment.orderId)
        assertThat(micros(second.expiresAt)).isEqualTo(micros(first.expiresAt))
        assertThat(reservationState(first.id)).isEqualTo("CANCELED|PAYMENT_EXPIRED")
        assertThat(paymentStatus(first.id)).isEqualTo("EXPIRED")
        assertThat(holdOf(slot.slotId)).isEqualTo(second.id)
    }

    @Test
    @DisplayName("H14 예약 칸 목록에서 내가 잡아 둔 칸은 고를 수 있고 다른 회원에게는 막혀 있다")
    fun openSlotsShowMyHoldAsAvailable() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        fixture.createReservation(user.id, slot)
        val other = fixture.persistUser()

        // when
        val mine = openSlot(slot.productId, slot.slotId, user.id)
        val theirs = openSlot(slot.productId, slot.slotId, other.id)

        // then
        assertThat(mine.available).isTrue()
        assertThat(mine.heldByMe).isTrue()
        assertThat(theirs.available).isFalse()
        assertThat(theirs.heldByMe).isFalse()
    }

    @Test
    @DisplayName("H6 다른 회원이 잡은 칸은 지금처럼 SLOT_HELD 로 거절한다")
    fun otherMembersHoldIsRejected() {
        // given
        val slot = fixture.persistOpenSlot()
        fixture.createReservation(fixture.persistUser().id, slot)
        val latecomer = fixture.persistUser()

        // when
        val error = assertThrows(CustomException::class.java) { fixture.createReservation(latecomer.id, slot) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("RESERVATION_SLOT_HELD")
        assertThat(reservationCount(slot.slotId)).isEqualTo(1)
    }

    @Test
    @DisplayName("H5 결제 승인 중이면 이어받지 않고 거절한다")
    fun confirmingPaymentIsNotResumed() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)
        jdbcTemplate.update("update payments set status = 'CONFIRMING' where reservation_id = ?", first.id)

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertThat(error.message).isEqualTo("결제 처리 중입니다. 잠시 후 다시 시도해 주세요.")
        assertThat(reservationState(first.id)).isEqualTo("PENDING|null")
    }

    @Test
    @DisplayName("H8 판매가 끝났으면 이어받지 않고 PRODUCT_NOT_ON_SALE 로 거절한다")
    fun saleEndedIsNotResumed() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)
        jdbcTemplate.update(
            "update products set sale_starts_at = now() - interval '2 day', sale_ends_at = now() - interval '1 day' " +
                "where id = ?",
            slot.productId,
        )

        // when
        val error = assertThrows(CustomException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertThat(error.getExceptionType().errorCode).isEqualTo("PRODUCT_NOT_ON_SALE")
        assertThat(reservationState(first.id)).isEqualTo("PENDING|null")
    }

    @Test
    @DisplayName("H11 같은 상품의 다른 칸을 고르면 앞서 잡아 둔 칸을 풀고 만료 알림은 보내지 않는다")
    fun otherSlotOfSameProductReleasesPreviousHold() {
        // given
        val slot = fixture.persistOpenSlot()
        val other = otherSlotId(slot.productId, slot.slotId)
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)

        // when
        val second = create(user.id, slot.productId, other, slot.totalPrice)

        // then
        assertThat(second.resumed).isFalse()
        assertThat(reservationState(first.id)).isEqualTo("CANCELED|PAYMENT_EXPIRED")
        assertThat(paymentStatus(first.id)).isEqualTo("EXPIRED")
        assertThat(holdOf(slot.slotId)).isNull()
        assertThat(holdOf(other)).isEqualTo(second.id)
        assertThat(expiryNoticeCount(user.id)).isZero()
    }

    @Test
    @DisplayName("H12 다른 상품에 잡아 둔 칸은 건드리지 않는다")
    fun otherProductHoldIsKept() {
        // given
        val first = fixture.persistOpenSlot()
        val second = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val held = fixture.createReservation(user.id, first)

        // when
        fixture.createReservation(user.id, second)

        // then
        assertThat(reservationState(held.id)).isEqualTo("PENDING|null")
        assertThat(holdOf(first.slotId)).isEqualTo(held.id)
    }

    @Test
    @DisplayName("H13 앞 결제가 승인 중이면 앞 칸을 풀지 않는다")
    fun confirmingPreviousHoldIsKept() {
        // given
        val slot = fixture.persistOpenSlot()
        val other = otherSlotId(slot.productId, slot.slotId)
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)
        jdbcTemplate.update("update payments set status = 'CONFIRMING' where reservation_id = ?", first.id)

        // when
        create(user.id, slot.productId, other, slot.totalPrice)

        // then
        assertThat(reservationState(first.id)).isEqualTo("PENDING|null")
        assertThat(paymentStatus(first.id)).isEqualTo("CONFIRMING")
    }

    @Test
    @DisplayName("H13 새 칸 예약이 실패하면 앞 칸도 풀리지 않는다")
    fun failedNewSlotKeepsPreviousHold() {
        // given
        val slot = fixture.persistOpenSlot()
        val other = otherSlotId(slot.productId, slot.slotId)
        create(fixture.persistUser().id, slot.productId, other, slot.totalPrice)
        val user = fixture.persistUser()
        val first = fixture.createReservation(user.id, slot)

        // when
        assertThrows(CustomException::class.java) { create(user.id, slot.productId, other, slot.totalPrice) }

        // then
        assertThat(reservationState(first.id)).isEqualTo("PENDING|null")
        assertThat(holdOf(slot.slotId)).isEqualTo(first.id)
    }

    private fun openSlot(
        productId: Long,
        slotId: Long,
        userId: Long,
    ) = reservationSlotQueryService.upcomingSlots(productId, userId).first { it.reservationSlotId == slotId }

    @Test
    @DisplayName("H7·H11 같은 회원이 같은 상품의 두 칸을 동시에 고르면 멈추지 않고 내 결제 대기 예약은 하나만 남는다")
    fun concurrentSwapKeepsOnePendingHold() {
        // given
        val rounds = 5
        val outcomes = ConcurrentLinkedQueue<String>()
        repeat(rounds) {
            val slot = fixture.persistOpenSlot()
            val other = otherSlotId(slot.productId, slot.slotId)
            val user = fixture.persistUser()
            fixture.createReservation(user.id, slot)
            val start = CountDownLatch(1)
            val done = CountDownLatch(2)
            val pool = Executors.newFixedThreadPool(2)
            listOf(slot.slotId, other).forEach { target ->
                pool.submit {
                    start.await()
                    val result = runCatching { create(user.id, slot.productId, target, slot.totalPrice) }
                    outcomes.add(result.exceptionOrNull()?.javaClass?.simpleName ?: "ok")
                    done.countDown()
                }
            }

            // when
            start.countDown()
            val finished = done.await(30, TimeUnit.SECONDS)
            pool.shutdownNow()

            // then
            assertThat(finished).isTrue()
            assertThat(pendingCount(user.id, slot.productId)).isEqualTo(1)
            assertThat(orphanHoldCount(slot.productId)).isZero()
        }
        assertThat(outcomes).hasSize(rounds * 2)
    }

    private fun pendingCount(
        userId: Long,
        productId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservations r join reservation_slots s on s.id = r.reservation_slot_id " +
                "where r.user_id = ? and s.product_id = ? and r.status = 'PENDING'",
            Int::class.java,
            userId,
            productId,
        )!!

    private fun orphanHoldCount(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservation_slots s left join reservations r on r.id = s.hold_reservation_id " +
                "where s.product_id = ? and s.hold_reservation_id is not null " +
                "and (r.status is distinct from 'PENDING' or r.reservation_slot_id <> s.id)",
            Int::class.java,
            productId,
        )!!

    private fun micros(value: LocalDateTime?): LocalDateTime? =
        value?.plusNanos(HALF_MICRO_NANOS)?.truncatedTo(ChronoUnit.MICROS)

    private fun create(
        userId: Long,
        productId: Long,
        slotId: Long,
        totalPrice: BigDecimal,
    ) = reservationCommandService.createReservation(
        CreateReservationCommand(
            productId = productId,
            reservationSlotId = slotId,
            userId = userId,
            totalPrice = totalPrice,
        ),
    )

    private fun otherSlotId(
        productId: Long,
        exceptSlotId: Long,
    ): Long =
        jdbcTemplate.queryForObject(
            "select min(id) from reservation_slots where product_id = ? and id <> ?",
            Long::class.java,
            productId,
            exceptSlotId,
        )!!

    private fun reservationCount(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservations where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        )!!

    private fun reservationState(reservationId: Long): String =
        jdbcTemplate.queryForObject(
            "select status || '|' || coalesce(cancel_reason, 'null') from reservations where id = ?",
            String::class.java,
            reservationId,
        )!!

    private fun paymentStatus(reservationId: Long): String =
        jdbcTemplate.queryForObject(
            "select status from payments where reservation_id = ?",
            String::class.java,
            reservationId,
        )!!

    private fun holdOf(slotId: Long): Long? =
        jdbcTemplate
            .queryForList("select hold_reservation_id from reservation_slots where id = ?", Long::class.java, slotId)
            .firstOrNull()

    private fun expiryNoticeCount(userId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from notifications where user_id = ? and type = 'PAYMENT_EXPIRED'",
            Int::class.java,
            userId,
        )!!

    companion object {
        private const val HALF_MICRO_NANOS = 500L
    }
}
