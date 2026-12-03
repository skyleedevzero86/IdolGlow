package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductSaleExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

@DisplayName("상품 판매 기간 PostgreSQL")
class ProductSalePeriodPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var tossPaymentConfirmService: TossPaymentConfirmService

    @Autowired private lateinit var quickBookService: QuickBookService

    @Autowired private lateinit var reservationPaymentService: ReservationPaymentService

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var billingMethodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxed = true)
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    @Test
    @DisplayName("S4 판매가 끝난 상품은 예약을 409 PRODUCT_NOT_ON_SALE 로 거절하고 예약·칸이 그대로다")
    fun reservationAfterSaleEndIsRejected() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        endSale(slot.productId)

        // when
        val error = catchThrowableOfType(CustomException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ProductSaleExceptionType.NOT_ON_SALE)
        assertThat(error.getExceptionType().httpStatusCode).isEqualTo(409)
        assertThat(error.getExceptionType().errorCode).isEqualTo("PRODUCT_NOT_ON_SALE")
        assertThat(reservationCount(slot.slotId)).isZero()
        assertThat(slotHeldOrBooked(slot.slotId)).isFalse()
    }

    @Test
    @DisplayName("S4 판매 시작 전 상품은 예약을 409 PRODUCT_NOT_ON_SALE 로 거절한다")
    fun reservationBeforeSaleStartIsRejected() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val start = minuteNow().plusDays(1)
        setSalePeriod(slot.productId, start, start.plusDays(7))

        // when
        val error = catchThrowableOfType(CustomException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ProductSaleExceptionType.NOT_ON_SALE)
        assertThat(reservationCount(slot.slotId)).isZero()
    }

    @Test
    @DisplayName("D1 판매 종료 시각이 지난 그 1분 안의 예약은 받는다")
    fun reservationInsideAcceptedMinuteSucceeds() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val end = minuteNow()
        setSalePeriod(slot.productId, end.minusDays(1), end)

        // when
        val created = fixture.createReservation(user.id, slot)

        // then
        assertThat(reservationStatus(created.id)).isEqualTo("PENDING")
        assertThat(slotHeldOrBooked(slot.slotId)).isTrue()
    }

    @Test
    @DisplayName("D2 판매 기간이 없는 상품은 지금처럼 예약된다")
    fun productWithoutPeriodIsAlwaysOnSale() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()

        // when
        val created = fixture.createReservation(user.id, slot)

        // then
        assertThat(reservationStatus(created.id)).isEqualTo("PENDING")
    }

    @Test
    @DisplayName("D5 판매 기간 안이면 판매 종료 뒤 날짜의 체험 칸도 예약된다")
    fun slotAfterSaleEndCanBeBoughtDuringSale() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val now = minuteNow()
        setSalePeriod(slot.productId, now.minusDays(1), now.plusHours(1))

        // when
        val created = fixture.createReservation(user.id, slot)

        // then
        assertThat(reservationStatus(created.id)).isEqualTo("PENDING")
    }

    @Test
    @DisplayName("R10 시작 시각이 지난 체험 칸은 409 SLOT_ALREADY_STARTED 로 거절하고 칸이 그대로다")
    fun startedSlotIsRejected() {
        // given
        val user = fixture.persistUser()
        val past = persistSlotOn(LocalDate.now().minusDays(1))

        // when
        val error = catchThrowableOfType(CustomException::class.java) { fixture.createReservation(user.id, past) }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ReservationExceptionType.SLOT_ALREADY_STARTED)
        assertThat(error.getExceptionType().httpStatusCode).isEqualTo(409)
        assertThat(reservationCount(past.slotId)).isZero()
        assertThat(slotHeldOrBooked(past.slotId)).isFalse()
    }

    @Test
    @DisplayName("D3 결제창이 떠 있는 동안 판매가 끝나면 토스를 부르지 않고 409 로 거절하고 결제 FAILED·예약 CANCELED·칸이 풀린다")
    fun confirmAfterSaleEndDoesNotCallToss() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)
        endSale(slot.productId)

        // when
        val error =
            catchThrowableOfType(CustomException::class.java) {
                tossPaymentConfirmService.confirm(
                    user.id,
                    "pk-sale-closed",
                    created.payment.orderId,
                    created.payment.amount,
                    null,
                    null,
                )
            }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ProductSaleExceptionType.NOT_ON_SALE)
        verify(exactly = 0) { tossPaymentsApiClient.confirm(any(), any(), any(), any()) }
        assertThat(paymentStatus(created.id)).isEqualTo("FAILED")
        assertThat(reservationStatus(created.id)).isEqualTo("CANCELED")
        assertThat(slotHeldOrBooked(slot.slotId)).isFalse()
    }

    @Test
    @DisplayName("D3 판매 마감으로 거절된 결제를 다시 승인해도 토스를 부르지 않고 상태가 그대로다")
    fun repeatedConfirmAfterSaleEndChangesNothing() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)
        endSale(slot.productId)
        runCatching { confirm(user.id, created.payment.orderId, created.payment.amount) }

        // when
        val error =
            catchThrowableOfType(CustomException::class.java) {
                confirm(user.id, created.payment.orderId, created.payment.amount)
            }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ProductSaleExceptionType.NOT_ON_SALE)
        assertThat(error.getExceptionType().errorCode).isEqualTo("PRODUCT_NOT_ON_SALE")
        verify(exactly = 0) { tossPaymentsApiClient.confirm(any(), any(), any(), any()) }
        assertThat(paymentStatus(created.id)).isEqualTo("FAILED")
        assertThat(reservationStatus(created.id)).isEqualTo("CANCELED")
    }

    @Test
    @DisplayName("R9 이미 토스에 승인을 요청한 CONFIRMING 결제는 판매가 끝나도 FAILED 로 바꾸지 않고 토스 결과를 따른다")
    fun confirmingPaymentFollowsTossAfterSaleEnd() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)
        jdbcTemplate.update("update payments set status = 'CONFIRMING' where reservation_id = ?", created.id)
        endSale(slot.productId)
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns
            tossDone(created.payment.amount)

        // when
        confirm(user.id, created.payment.orderId, created.payment.amount)

        // then
        verify(exactly = 1) { tossPaymentsApiClient.confirm(any(), any(), any(), any()) }
        assertThat(paymentStatus(created.id)).isEqualTo("SUCCEEDED")
        assertThat(reservationStatus(created.id)).isEqualTo("BOOKED")
    }

    @Test
    @DisplayName("S3 바로 예약은 판매가 끝났으면 409 로 거절하고 카드 청구를 하지 않는다")
    fun quickBookAfterSaleEndDoesNotCharge() {
        // given
        val user = fixture.persistUser()
        persistDefaultCard(user.id)
        val slot = fixture.persistOpenSlot()
        endSale(slot.productId)
        val command =
            CreateReservationCommand(
                productId = slot.productId,
                reservationSlotId = slot.slotId,
                userId = user.id,
                totalPrice = slot.totalPrice,
            )

        // when
        val error = catchThrowableOfType(CustomException::class.java) { quickBookService.book(command) }

        // then
        assertThat(error.getExceptionType()).isEqualTo(ProductSaleExceptionType.NOT_ON_SALE)
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertThat(reservationCount(slot.slotId)).isZero()
    }

    @Test
    @DisplayName("D3 모의 결제 성공이 판매 마감 뒤에 오면 성공 대신 실패 처리하고 칸을 푼다")
    fun mockSuccessAfterSaleEndFails() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)
        endSale(slot.productId)

        // when
        val result = reservationPaymentService.handleMockPaymentSucceeded(created.payment.paymentReference)

        // then
        assertThat(result.saleClosed).isTrue()
        assertThat(paymentStatus(created.id)).isEqualTo("FAILED")
        assertThat(reservationStatus(created.id)).isEqualTo("CANCELED")
        assertThat(slotHeldOrBooked(slot.slotId)).isFalse()
    }

    @Test
    @DisplayName("D3 모의 결제 성공이 판매 중에 오면 예약이 확정된다")
    fun mockSuccessDuringSaleBooks() {
        // given
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)

        // when
        val result = reservationPaymentService.handleMockPaymentSucceeded(created.payment.paymentReference)

        // then
        assertThat(result.saleClosed).isFalse()
        assertThat(paymentStatus(created.id)).isEqualTo("SUCCEEDED")
        assertThat(reservationStatus(created.id)).isEqualTo("BOOKED")
    }

    private fun confirm(
        userId: Long,
        orderId: String,
        amount: BigDecimal,
    ) = tossPaymentConfirmService.confirm(userId, "pk-repeat", orderId, amount, null, null)

    private fun tossDone(amount: BigDecimal): TossApiResponse {
        val body =
            """{"paymentKey":"pk-repeat","status":"DONE","totalAmount":${amount.toLong()},""" +
                """"approvedAt":"2026-12-01T09:00:00+09:00"}"""
        val json = ObjectMapper().readTree(body)
        return TossApiResponse(200, json, json.toString())
    }

    private fun minuteNow(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)

    private fun endSale(productId: Long) {
        val end = minuteNow().minusMinutes(3)
        setSalePeriod(productId, end.minusDays(1), end)
    }

    private fun setSalePeriod(
        productId: Long,
        start: LocalDateTime,
        end: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "update products set sale_starts_at = ?, sale_ends_at = ? where id = ?",
            start,
            end,
            productId,
        )
    }

    private fun persistSlotOn(date: LocalDate): PostgresReservationFixture.OpenSlot {
        val product =
            productCommandRepository.save(
                Product.createWithTimeSlots(
                    name = "지난칸${UUID.randomUUID().toString().take(8)}",
                    description = "설명",
                    basePrice = BigDecimal("10000"),
                    options = emptyList(),
                    tagNames = emptyList(),
                    slotStartDate = date,
                    slotEndDate = date,
                ),
            )
        val slot = product.reservationSlots.first()
        return PostgresReservationFixture.OpenSlot(product.id, slot.id, product.totalPrice)
    }

    private fun persistDefaultCard(userId: Long) {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(6)
        billingMethodRepository.save(
            TossBillingMethod(
                userId = userId,
                customerKey = "idolglow-user-$userId",
                billingKey = "bk-$suffix",
                isDefault = true,
            ),
        )
    }

    private fun reservationCount(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservations where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        )!!

    private fun reservationStatus(reservationId: Long): String =
        jdbcTemplate.queryForObject("select status from reservations where id = ?", String::class.java, reservationId)!!

    private fun paymentStatus(reservationId: Long): String =
        jdbcTemplate.queryForObject(
            "select status from payments where reservation_id = ?",
            String::class.java,
            reservationId,
        )!!

    private fun slotHeldOrBooked(slotId: Long): Boolean =
        jdbcTemplate.queryForObject(
            "select is_booked or hold_reservation_id is not null from reservation_slots where id = ?",
            Boolean::class.java,
            slotId,
        )!!
}
