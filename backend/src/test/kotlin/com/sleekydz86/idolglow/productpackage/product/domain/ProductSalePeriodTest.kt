package com.sleekydz86.idolglow.productpackage.product.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductSaleExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import java.time.LocalDateTime

@DisplayName("상품 판매 기간")
class ProductSalePeriodTest {
    @ParameterizedTest(name = "{0} 이면 {1}")
    @CsvSource(
        "2026-11-01T08:59:59.999, BEFORE_SALE",
        "2026-11-01T09:00:00, ON_SALE",
        "2026-12-01T01:00:00, ON_SALE",
        "2026-12-01T01:01:59.999999999, ON_SALE",
        "2026-12-01T01:02:00, SALE_ENDED",
    )
    @DisplayName("R5~R7 시작 정각부터 종료 시각 뒤 1분까지 판매 중이고 그다음부터 판매 종료다")
    fun statusAtBoundaries(
        now: LocalDateTime,
        expected: ProductSaleStatus,
    ) {
        // given
        val period = ProductSalePeriod.of(START, END)!!

        // when
        val status = period.status(now)

        // then
        assertEquals(expected, status)
    }

    @Test
    @DisplayName("R4 판매 기간을 둘 다 비우면 기간이 없고 상품은 늘 판매 중이다")
    fun emptyPeriodMeansAlwaysOnSale() {
        // given
        val product = product()

        // when
        product.changeSalePeriod(null, null)

        // then
        assertNull(product.salePeriod)
        assertEquals(ProductSaleStatus.ON_SALE, product.saleStatus(LocalDateTime.of(2099, 1, 1, 0, 0)))
    }

    @Test
    @DisplayName("R2 시작 일시만 넣으면 거절한다")
    fun rejectsStartOnly() {
        // given
        val startOnly = START

        // when
        val error = assertThrows<IllegalArgumentException> { ProductSalePeriod.of(startOnly, null) }

        // then
        assertEquals("판매 기간은 시작 일시와 종료 일시를 함께 입력해야 합니다.", error.message)
    }

    @Test
    @DisplayName("R2 종료 일시만 넣으면 거절한다")
    fun rejectsEndOnly() {
        // given
        val endOnly = END

        // when
        val error = assertThrows<IllegalArgumentException> { ProductSalePeriod.of(null, endOnly) }

        // then
        assertEquals("판매 기간은 시작 일시와 종료 일시를 함께 입력해야 합니다.", error.message)
    }

    @ParameterizedTest(name = "종료 {0}")
    @CsvSource("2026-11-01T09:00", "2026-11-01T08:59")
    @DisplayName("R3 종료 일시가 시작 일시와 같거나 빠르면 거절한다")
    fun rejectsEndNotAfterStart(end: LocalDateTime) {
        // given
        val start = START

        // when
        val error = assertThrows<IllegalArgumentException> { ProductSalePeriod.of(start, end) }

        // then
        assertEquals("판매 종료 일시는 판매 시작 일시보다 늦어야 합니다.", error.message)
    }

    @ParameterizedTest(name = "{0} ~ {1}")
    @CsvSource(
        "2026-11-01T09:00:30, 2026-12-01T01:00",
        "2026-11-01T09:00, 2026-12-01T01:00:00.5",
    )
    @DisplayName("R1 초나 그보다 작은 단위가 있으면 거절한다")
    fun rejectsSeconds(
        start: LocalDateTime,
        end: LocalDateTime,
    ) {
        // given
        val input = start to end

        // when
        val error = assertThrows<IllegalArgumentException> { ProductSalePeriod.of(input.first, input.second) }

        // then
        assertEquals("판매 기간은 분 단위까지만 입력할 수 있습니다.", error.message)
    }

    @Test
    @DisplayName("R8 판매 중이 아니면 PRODUCT_NOT_ON_SALE 로 거절한다")
    fun assertOnSaleRejectsEndedSale() {
        // given
        val product = product()
        product.changeSalePeriod(START, END)

        // when
        val error =
            assertThrows<CustomException> { product.assertOnSale(LocalDateTime.of(2026, 12, 1, 1, 2)) }

        // then
        assertEquals(ProductSaleExceptionType.NOT_ON_SALE, error.getExceptionType())
        assertEquals("PRODUCT_NOT_ON_SALE", error.getExceptionType().errorCode)
    }

    private fun product(): Product = Product(name = "판매 기간 상품", description = "설명", basePrice = BigDecimal.TEN)

    companion object {
        private val START: LocalDateTime = LocalDateTime.of(2026, 11, 1, 9, 0)
        private val END: LocalDateTime = LocalDateTime.of(2026, 12, 1, 1, 0)
    }
}
