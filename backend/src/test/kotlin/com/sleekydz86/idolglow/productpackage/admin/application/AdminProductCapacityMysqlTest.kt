package com.sleekydz86.idolglow.productpackage.admin.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.product.application.dto.CreateProductCommand
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@DisplayName("관리자 상품 수정 허용 인원 MySQL")
class AdminProductCapacityMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var adminCatalogService: AdminCatalogService

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Test
    @DisplayName("관리자가 슬롯 잠금을 기다리는 사이 늘어난 예약을 보고 팔린 수보다 작게 줄이지 못한다")
    fun capacityChangeSeesBookingsCommittedWhileWaitingForLock() {
        // given
        val slot = fixture.persistOpenSlot()
        jdbcTemplate.update(
            "update reservation_slots set capacity = ? where product_id = ?",
            START_CAPACITY,
            slot.productId,
        )
        jdbcTemplate.update(
            "update products set slot_capacity = ?, per_member_limit = ? where id = ?",
            START_CAPACITY,
            START_CAPACITY,
            slot.productId,
        )
        val booker = fixture.persistUser().id
        val reservationId = book(booker, slot)
        val admin = fixture.persistUser().id
        val holder = TransactionTemplate(transactionManager)
        val adminResult = CompletableFuture<Throwable?>()

        // when
        holder.executeWithoutResult {
            jdbcTemplate.queryForList("select id from reservation_slots where id = ? for update", slot.slotId)
            jdbcTemplate.update("update reservations set quantity = ? where id = ?", GROWN_QUANTITY, reservationId)
            Thread { adminResult.complete(updateCapacityAs(admin, slot.productId)) }.start()
            waitUntilAdminWaitsForLock()
        }
        val error = adminResult.get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        assertThat((error as? CustomException)?.getExceptionType()?.errorCode).isEqualTo("CAPACITY_BELOW_SOLD")
        assertThat(capacityOf(slot.slotId)).isEqualTo(START_CAPACITY)
    }

    private fun book(
        userId: Long,
        slot: PostgresReservationFixture.OpenSlot,
    ): Long =
        reservationCommandService
            .createReservation(
                CreateReservationCommand(
                    productId = slot.productId,
                    reservationSlotId = slot.slotId,
                    userId = userId,
                    totalPrice = slot.totalPrice,
                    quantity = 1,
                ),
            ).id

    private fun updateCapacityAs(
        adminId: Long,
        productId: Long,
    ): Throwable? {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(adminId.toString(), "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        return try {
            adminCatalogService.updateProduct(
                productId,
                CreateProductCommand(
                    name = "수정",
                    description = "설명",
                    slotStartDate = null,
                    slotEndDate = null,
                    slotCapacity = REDUCED_CAPACITY,
                    perMemberLimit = 1,
                ),
            )
            null
        } catch (error: CustomException) {
            error
        } catch (error: IllegalArgumentException) {
            error
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    private fun waitUntilAdminWaitsForLock() {
        val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(WAIT_SECONDS)
        while (System.currentTimeMillis() < deadline) {
            val waiting =
                jdbcTemplate.queryForObject(
                    "select count(*) from information_schema.processlist " +
                        "where id <> connection_id() and lower(info) like '%reservation_slots%for update%'",
                    Int::class.java,
                )!!
            if (waiting > 0) return
            Thread.sleep(POLL_MILLIS)
        }
        error("관리자 수정이 슬롯 잠금을 기다리지 않았습니다.")
    }

    private fun capacityOf(slotId: Long): Int =
        jdbcTemplate.queryForObject("select capacity from reservation_slots where id = ?", Int::class.java, slotId)!!

    companion object {
        private const val START_CAPACITY: Int = 5
        private const val REDUCED_CAPACITY: Int = 2
        private const val GROWN_QUANTITY: Int = 3
        private const val WAIT_SECONDS: Long = 30
        private const val POLL_MILLIS: Long = 50
    }
}
