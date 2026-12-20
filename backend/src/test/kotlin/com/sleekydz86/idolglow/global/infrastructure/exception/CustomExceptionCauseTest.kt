package com.sleekydz86.idolglow.global.infrastructure.exception

import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("업무 예외의 원인 보존")
class CustomExceptionCauseTest {
    @DisplayName("원인 없이 만든 업무 예외에 나중에 원인을 붙일 수 있고 오류 종류는 그대로다")
    @Test
    fun causeCanBeAttachedLater() {
        // given
        val origin = IllegalArgumentException("원인")

        // when
        val thrown = CustomException(CouponExceptionType.NOT_FOUND).apply { initCause(origin) }

        // then
        assertSame(origin, thrown.cause)
        assertEquals(CouponExceptionType.NOT_FOUND, thrown.getExceptionType())
    }

    @DisplayName("만들 때 준 원인은 그대로 남고 원인을 주지 않으면 비어 있다")
    @Test
    fun constructorCauseIsKept() {
        // given
        val origin = IllegalStateException("원인")

        // when
        val withCause = CustomException(CouponExceptionType.INVALID, cause = origin)
        val withoutCause = CustomException(CouponExceptionType.INVALID, detail = "칸")

        // then
        assertSame(origin, withCause.cause)
        assertNull(withoutCause.cause)
        assertEquals("[COUPON_INVALID]: 쿠폰 정보가 올바르지 않습니다. 칸", withoutCause.message)
    }
}
