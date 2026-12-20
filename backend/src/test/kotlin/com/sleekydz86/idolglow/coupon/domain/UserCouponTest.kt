package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

@DisplayName("발급 쿠폰 상태 전이")
class UserCouponTest {
    @DisplayName("사용 예약 뒤 같은 결제로 승인되면 USED 가 되고 같은 승인이 다시 와도 바뀌지 않는다")
    @Test
    fun reserveThenUseIsIdempotent() {
        // given
        val coupon = userCoupon()
        coupon.reserve(RESERVATION, PAYMENT)

        // when
        val first = coupon.markUsed(PAYMENT, NOW)
        val second = coupon.markUsed(PAYMENT, NOW)

        // then
        assertTrue(first)
        assertFalse(second)
        assertEquals(UserCouponStatus.USED, coupon.status)
    }

    @DisplayName("다른 결제 번호로 사용 처리하면 COUPON_STATE_INVALID 이다")
    @Test
    fun useWithOtherPaymentIsRejected() {
        // given
        val coupon = userCoupon()
        coupon.reserve(RESERVATION, PAYMENT)

        // when
        val error = assertThrows<CustomException> { coupon.markUsed(PAYMENT + 1, NOW) }

        // then
        assertEquals(CouponExceptionType.STATE_INVALID, error.getExceptionType())
        assertEquals(UserCouponStatus.RESERVED, coupon.status)
    }

    @DisplayName("실패 반환은 기한 안이면 AVAILABLE, 지났으면 EXPIRED 이고 묶인 예약을 지운다")
    @Test
    fun releaseDependsOnExpiry() {
        // given
        val inTime = userCoupon()
        val late = userCoupon()
        inTime.reserve(RESERVATION, PAYMENT)
        late.reserve(RESERVATION, PAYMENT)

        // when
        inTime.release(PAYMENT, NOW)
        late.release(PAYMENT, EXPIRES.plusSeconds(1))

        // then
        assertEquals(UserCouponStatus.AVAILABLE, inTime.status)
        assertEquals(UserCouponStatus.EXPIRED, late.status)
        assertNull(inTime.reservationId)
        assertNull(late.paymentId)
    }

    @DisplayName("USED 쿠폰은 실패 반환으로 돌아가지 않고 환불 복원으로만 돌아간다")
    @Test
    fun usedOnlyRestoresByRefund() {
        // given
        val coupon = userCoupon()
        coupon.reserve(RESERVATION, PAYMENT)
        coupon.markUsed(PAYMENT, NOW)

        // when
        val released = coupon.release(PAYMENT, NOW)
        val restored = coupon.restoreAfterRefund(PAYMENT, NOW)
        val again = coupon.restoreAfterRefund(PAYMENT, NOW)

        // then
        assertFalse(released)
        assertTrue(restored)
        assertFalse(again)
        assertEquals(UserCouponStatus.AVAILABLE, coupon.status)
    }

    @DisplayName("사용 중이거나 사용한 쿠폰은 회수할 수 없다")
    @Test
    fun revokeOnlyAvailable() {
        // given
        val reserved = userCoupon().also { it.reserve(RESERVATION, PAYMENT) }
        val available = userCoupon()

        // when
        val error = assertThrows<CustomException> { reserved.revoke() }
        available.revoke()

        // then
        assertEquals(CouponExceptionType.NOT_REVOCABLE, error.getExceptionType())
        assertEquals(UserCouponStatus.REVOKED, available.status)
    }

    @DisplayName("끝난 정의의 쿠폰은 쓸 때 COUPON_ENDED, 기한 지난 쿠폰은 COUPON_EXPIRED, 남의 쿠폰은 COUPON_NOT_OWNED 이다")
    @Test
    fun usabilityErrors() {
        // given
        val ended = userCoupon().also { it.coupon.changeStatus(CouponStatus.ENDED) }
        val coupon = userCoupon()

        // when
        val endedError = assertThrows<CustomException> { ended.assertUsableBy(OWNER, PRODUCT, NOW) }
        val expiredError = assertThrows<CustomException> { coupon.assertUsableBy(OWNER, PRODUCT, EXPIRES) }
        val ownerError = assertThrows<CustomException> { coupon.assertUsableBy(OWNER + 1, PRODUCT, NOW) }

        // then
        assertEquals(CouponExceptionType.ENDED, endedError.getExceptionType())
        assertEquals(CouponExceptionType.EXPIRED, expiredError.getExceptionType())
        assertEquals(CouponExceptionType.NOT_OWNED, ownerError.getExceptionType())
    }

    @DisplayName("멈춘 정의의 쿠폰은 이미 받은 회원이 쓸 수 있다")
    @Test
    fun pausedCouponStillUsable() {
        // given
        val coupon = userCoupon().also { it.coupon.changeStatus(CouponStatus.PAUSED) }

        // when
        coupon.assertUsableBy(OWNER, PRODUCT, NOW)

        // then
        assertEquals(UserCouponStatus.AVAILABLE, coupon.status)
    }

    @DisplayName("정의 상태는 표에 없는 전이를 COUPON_STATE_INVALID 로 막는다")
    @Test
    fun definitionTransitions() {
        // given
        val ended = userCoupon().coupon.also { it.changeStatus(CouponStatus.ENDED) }

        // when
        val error = assertThrows<CustomException> { ended.changeStatus(CouponStatus.ACTIVE) }

        // then
        assertEquals(CouponExceptionType.STATE_INVALID, error.getExceptionType())
        assertTrue(CouponStatus.DRAFT.canMoveTo(CouponStatus.ACTIVE))
        assertFalse(CouponStatus.DRAFT.canMoveTo(CouponStatus.PAUSED))
        assertFalse(CouponStatus.PAUSED.canMoveTo(CouponStatus.DRAFT))
    }

    private fun userCoupon(): UserCoupon {
        val coupon =
            Coupon.create(
                CouponDraft(
                    name = "할인",
                    guideText = "",
                    policy = CouponPolicy(CouponDiscountType.FIXED_AMOUNT, 1000, null, null),
                    productScope = CouponProductScope.ALL,
                    productIds = emptySet(),
                    issueMode = CouponIssueMode.CLAIM,
                    issueStartsAt = NOW.minusDays(1),
                    issueEndsAt = NOW.plusDays(1),
                    validUntil = EXPIRES,
                    validDays = null,
                    perUserLimit = 1,
                    totalLimit = 10,
                ),
            )
        coupon.changeStatus(CouponStatus.ACTIVE)
        return UserCoupon(coupon = coupon, userId = OWNER, issueSeq = 1, expiresAt = EXPIRES)
    }

    companion object {
        private val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 20, 10, 0)
        private val EXPIRES: LocalDateTime = NOW.plusDays(7)
        private const val OWNER = 7L
        private const val PRODUCT = 3L
        private const val RESERVATION = 11L
        private const val PAYMENT = 21L
    }
}
