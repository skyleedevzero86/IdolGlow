package com.sleekydz86.idolglow.review.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.image.application.ImageEventPublisher
import com.sleekydz86.idolglow.productpackage.product.application.ProductEventCalendar
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import com.sleekydz86.idolglow.review.application.dto.CreateProductReviewCommand
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.domain.ProductReviewRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@DisplayName("리뷰 작성의 방문일 기준")
class ProductReviewVisitDateTest {
    private val productRepository = mockk<ProductRepository>()
    private val productReviewRepository = mockk<ProductReviewRepository>()
    private val reservationRepository = mockk<ReservationRepository>()
    private val imageEventPublisher = mockk<ImageEventPublisher>(relaxed = true)
    private val productAggregateCounter = mockk<ProductAggregateCounter>(relaxed = true)
    private val earlyMorningInSeoul =
        ProductEventCalendar().apply {
            clock = Clock.fixed(Instant.parse("2030-01-09T18:30:00Z"), ZoneOffset.UTC)
        }
    private val service =
        ProductReviewCommandService(
            productRepository,
            productReviewRepository,
            reservationRepository,
            imageEventPublisher,
            productAggregateCounter,
            earlyMorningInSeoul,
            mockk(relaxed = true),
        )

    @DisplayName("한국 시간 새벽 3시 30분에 어제 방문한 예약의 리뷰를 받는다 (R17)")
    @Test
    fun acceptsVisitOnTheDayBeforeToday() {
        // given
        givenBookedReservationVisitedOn(TODAY.minusDays(1))
        val saved = slot<ProductReview>()
        every { productReviewRepository.save(capture(saved)) } answers { saved.captured }

        // when
        service.createReview(COMMAND)

        // then
        assertThat(saved.captured.reservationId).isEqualTo(RESERVATION_ID)
        verify(exactly = 1) { productAggregateCounter.changeReviewAggregate(PRODUCT_ID, 1L, 4L) }
    }

    @DisplayName("한국 날짜로 오늘 방문하는 예약의 리뷰는 거절하고 저장하지 않는다 (R17)")
    @Test
    fun rejectsVisitOnToday() {
        // given
        givenBookedReservationVisitedOn(TODAY)

        // when // then
        assertThatThrownBy { service.createReview(COMMAND) }
            .isInstanceOf(CustomException::class.java)
            .satisfies({
                assertThat((it as CustomException).getExceptionType().errorCode)
                    .isEqualTo("PRODUCT_REVIEW_BEFORE_VISIT")
            })
            .hasMessageContaining("방문일 이후에만 리뷰를 작성할 수 있습니다.")
        verify(exactly = 0) { productReviewRepository.save(any()) }
        verify(exactly = 0) { productAggregateCounter.changeReviewAggregate(any(), any(), any()) }
    }

    @DisplayName("R27 이미 리뷰가 달린 예약으로 쓰면 PRODUCT_REVIEW_RESERVATION_ALREADY_USED 로 거절하고 저장하지 않는다")
    @Test
    fun rejectsReservationAlreadyReviewed() {
        // given
        givenBookedReservationVisitedOn(TODAY.minusDays(1))
        every { productReviewRepository.existsByReservationId(RESERVATION_ID) } returns true

        // when // then
        assertThatThrownBy { service.createReview(COMMAND) }
            .isInstanceOf(CustomException::class.java)
            .satisfies({
                assertThat((it as CustomException).getExceptionType().errorCode)
                    .isEqualTo("PRODUCT_REVIEW_RESERVATION_ALREADY_USED")
            })
        verify(exactly = 0) { productReviewRepository.save(any()) }
    }

    private fun givenBookedReservationVisitedOn(visitDate: LocalDate) {
        val product = mockk<Product>(relaxed = true)
        every { product.id } returns PRODUCT_ID
        val reservation = mockk<Reservation>(relaxed = true)
        every { reservation.id } returns RESERVATION_ID
        every { reservation.reservationSlot.product.id } returns PRODUCT_ID
        every { reservation.status } returns ReservationStatus.BOOKED
        every { reservation.visitDate } returns visitDate
        every { productRepository.findById(PRODUCT_ID) } returns product
        every { productReviewRepository.findByProductIdAndUserId(PRODUCT_ID, USER_ID) } returns null
        every { reservationRepository.findByIdWithSlotAndProduct(RESERVATION_ID) } returns reservation
        every { productReviewRepository.existsByReservationId(RESERVATION_ID) } returns false
    }

    companion object {
        private const val PRODUCT_ID = 10L
        private const val USER_ID = 20L
        private const val RESERVATION_ID = 30L
        private val TODAY: LocalDate = LocalDate.of(2030, 1, 10)
        private val COMMAND = CreateProductReviewCommand(PRODUCT_ID, USER_ID, RESERVATION_ID, 4, "좋았어요")
    }
}
