package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("여러 명 칸 빈자리·웨이팅·내 결제 대기 표시 PostgreSQL")
class ReservationSlotMultiCapacityPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var reservationSlotQueryService: ReservationSlotQueryService

    @Autowired private lateinit var waitlistService: ReservationSlotWaitlistService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Test
    @DisplayName("허용 2 칸이 2명으로 다 차면 다른 회원의 시간 목록에 예약 불가로 나온다")
    fun fullMultiSlotIsNotAvailable() {
        // given
        val slot = capacitySlot(capacity = 2)
        create(fixture.persistUser().id, slot)
        create(fixture.persistUser().id, slot)

        // when
        val view = slotView(fixture.persistUser().id, slot)

        // then
        assertThat(view.available).isFalse()
        assertThat(view.heldByMe).isFalse()
    }

    @Test
    @DisplayName("허용 2 칸이 다 차면 다른 회원이 웨이팅을 등록할 수 있다")
    fun fullMultiSlotAcceptsWaitlist() {
        // given
        val slot = capacitySlot(capacity = 2)
        create(fixture.persistUser().id, slot)
        create(fixture.persistUser().id, slot)
        val waiter = fixture.persistUser().id

        // when
        val entry = waitlistService.register(waiter, slot.productId, slot.slotId)

        // then
        assertThat(entry.reservationSlotId).isEqualTo(slot.slotId)
        assertThat(waitlistCount(slot.slotId)).isEqualTo(1)
    }

    @Test
    @DisplayName("허용 3 칸에 1명이 남아 있으면 웨이팅 등록은 거절한다")
    fun openMultiSlotRejectsWaitlist() {
        // given
        val slot = capacitySlot(capacity = 3)
        create(fixture.persistUser().id, slot)
        create(fixture.persistUser().id, slot)
        val waiter = fixture.persistUser().id

        // when
        val error = runCatching { waitlistService.register(waiter, slot.productId, slot.slotId) }.exceptionOrNull()

        // then
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(error?.message).isEqualTo("예약 가능한 슬롯에는 웨이팅을 등록할 수 없습니다.")
        assertThat(waitlistCount(slot.slotId)).isZero()
    }

    @Test
    @DisplayName("허용 3 칸에서 내가 결제 대기 중이면 내 시간 목록에 heldByMe 로 나온다")
    fun ownPendingOnMultiSlotIsHeldByMe() {
        // given
        val slot = capacitySlot(capacity = 3)
        val user = fixture.persistUser().id
        create(user, slot)

        // when
        val view = slotView(user, slot)

        // then
        assertThat(view.heldByMe).isTrue()
        assertThat(view.available).isTrue()
    }

    private fun slotView(
        userId: Long,
        slot: PostgresReservationFixture.OpenSlot,
    ) = reservationSlotQueryService
        .upcomingSlots(slot.productId, userId)
        .single { it.reservationSlotId == slot.slotId }

    private fun capacitySlot(capacity: Int): PostgresReservationFixture.OpenSlot {
        val slot = fixture.persistOpenSlot()
        jdbcTemplate.update("update reservation_slots set capacity = ? where id = ?", capacity, slot.slotId)
        jdbcTemplate.update("update products set per_member_limit = ? where id = ?", capacity, slot.productId)
        return slot
    }

    private fun create(
        userId: Long,
        slot: PostgresReservationFixture.OpenSlot,
    ) {
        reservationCommandService.createReservation(
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = userId,
                totalPrice = slot.totalPrice,
                quantity = 1,
            ),
        )
    }

    private fun waitlistCount(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservation_slot_waitlist where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        )!!
}
