package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("쿠폰 할인 계산과 할인 값 범위")
class CouponPolicyTest {
    @DisplayName("정률 할인은 원 단위로 내림하고 최대 할인액을 넘지 않는다")
    @ParameterizedTest(name = "주문 {0}원 {1}% 최대 {2} → {3}원")
    @CsvSource(
        "9999, 10, , 999",
        "10000, 10, , 1000",
        "10009, 15, , 1501",
        "100000, 30, 5000, 5000",
        "10000, 30, 5000, 3000",
        "1, 90, , 0",
    )
    fun percentFloorsAndCaps(
        order: Long,
        rate: Long,
        max: Long?,
        expected: Long,
    ) {
        // given
        val policy = CouponPolicy(CouponDiscountType.PERCENT, rate, max, null)

        // when
        val discount = policy.discountFor(order)

        // then
        assertEquals(expected, discount)
    }

    @DisplayName("정액 할인은 할인 값과 주문 금액 중 작은 값이다")
    @ParameterizedTest(name = "주문 {0}원 정액 {1} → {2}원")
    @CsvSource("10000, 3000, 3000", "3000, 3000, 3000", "2999, 3000, 2999")
    fun fixedNeverExceedsOrder(
        order: Long,
        value: Long,
        expected: Long,
    ) {
        // given
        val policy = CouponPolicy(CouponDiscountType.FIXED_AMOUNT, value, null, null)

        // when
        val discount = policy.discountFor(order)

        // then
        assertEquals(expected, discount)
    }

    @DisplayName("최소 주문 금액은 같으면 통과하고 1원 모자라면 통과하지 않는다")
    @Test
    fun minimumOrderBoundary() {
        // given
        val policy = CouponPolicy(CouponDiscountType.FIXED_AMOUNT, 1000, null, 30000)

        // when
        val exact = policy.meetsMinimum(30000)
        val short = policy.meetsMinimum(29999)

        // then
        assertTrue(exact)
        assertFalse(short)
    }

    @DisplayName("할인 값 범위의 양 끝은 받고 바깥은 COUPON_INVALID 로 거절한다")
    @ParameterizedTest(name = "{0} {1} 허용={2}")
    @CsvSource(
        "FIXED_AMOUNT, 0, false",
        "FIXED_AMOUNT, 1, true",
        "FIXED_AMOUNT, 1000000, true",
        "FIXED_AMOUNT, 1000001, false",
        "PERCENT, 0, false",
        "PERCENT, 1, true",
        "PERCENT, 90, true",
        "PERCENT, 91, false",
    )
    fun discountValueRange(
        type: CouponDiscountType,
        value: Long,
        allowed: Boolean,
    ) {
        // given
        val policy = CouponPolicy(type, value, null, null)

        // when
        val action = { policy.validate() }

        // then
        assertValidity(allowed, action)
    }

    @DisplayName("최대 할인액과 최소 주문 금액은 1원부터 1천만 원까지만 받는다")
    @ParameterizedTest(name = "최대 {0} 최소 {1} 허용={2}")
    @CsvSource(
        "0, , false",
        "1, , true",
        "10000000, , true",
        "10000001, , false",
        ", 0, false",
        ", 1, true",
        ", 10000000, true",
        ", 10000001, false",
    )
    fun amountRange(
        max: Long?,
        min: Long?,
        allowed: Boolean,
    ) {
        // given
        val policy = CouponPolicy(CouponDiscountType.PERCENT, 10, max, min)

        // when
        val action = { policy.validate() }

        // then
        assertValidity(allowed, action)
    }

    @DisplayName("정액 쿠폰에는 최대 할인액을 둘 수 없다")
    @Test
    fun fixedWithMaxIsInvalid() {
        // given
        val policy = CouponPolicy(CouponDiscountType.FIXED_AMOUNT, 1000, 500, null)

        // when
        val error = assertThrows<CustomException> { policy.validate() }

        // then
        assertEquals(CouponExceptionType.INVALID, error.getExceptionType())
    }

    private fun assertValidity(
        allowed: Boolean,
        action: () -> Unit,
    ) {
        if (allowed) {
            assertDoesNotThrow(action)
            return
        }
        val error = assertThrows<CustomException> { action() }
        assertEquals(CouponExceptionType.INVALID, error.getExceptionType())
    }
}
