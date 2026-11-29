package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.wish.domain.SlotWish
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("시간 칸 찜 저장 PostgreSQL")
class SlotWishPersistencePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var slotWishRepository: SlotWishJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("W4 같은 회원이 같은 시간 칸을 두 번 찜하면 고유 제약으로 거절하고 한 줄만 남는다")
    @Test
    fun sameSlotTwiceRejected() {
        // given
        val user = fixture.persistUser()
        val slot = slotRepository.findById(fixture.persistOpenSlot().slotId).orElseThrow()
        slotWishRepository.saveAndFlush(SlotWish(userId = user.id, reservationSlot = slot))

        // when
        val error =
            assertThrows<DataIntegrityViolationException> {
                slotWishRepository.saveAndFlush(SlotWish(userId = user.id, reservationSlot = slot))
            }

        // then
        assertEquals(1, countSlotWishes(slot.id), "error=$error")
    }

    @DisplayName("W7 관리자가 시간 칸을 지우면 데이터베이스가 그 칸의 찜도 함께 지운다")
    @Test
    fun deletingSlotDeletesWishes() {
        // given
        val user = fixture.persistUser()
        val other = fixture.persistUser()
        val slot = slotRepository.findById(fixture.persistOpenSlot().slotId).orElseThrow()
        slotWishRepository.saveAndFlush(SlotWish(userId = user.id, reservationSlot = slot))
        slotWishRepository.saveAndFlush(SlotWish(userId = other.id, reservationSlot = slot))

        // when
        jdbcTemplate.update("delete from reservation_slots where id = ?", slot.id)

        // then
        assertEquals(0, countSlotWishes(slot.id))
    }

    private fun countSlotWishes(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from slot_wishes where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        ) ?: 0
}
