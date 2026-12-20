package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDateTime

@DisplayName("쿠폰 정의 입력 범위")
class CouponDraftTest {
    @DisplayName("이름은 양 끝의 공백과 U+00A0 을 잘라 저장한다")
    @Test
    fun nameTrimsSpacesAndNoBreakSpace() {
        // given
        val draft = draft(name = "\u00A0 첫 예약 할인 \u00A0")

        // when
        val normalized = draft.normalized()

        // then
        assertEquals("첫 예약 할인", normalized.name)
    }

    @DisplayName("이름은 코드 포인트 60개까지 받고 61개는 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "🎫", "割", "ク"])
    fun nameLengthCountsCodePoints(unit: String) {
        // given
        val sixty = draft(name = unit.repeat(60))
        val sixtyOne = draft(name = unit.repeat(61))

        // when
        val kept = sixty.normalized().name

        // then
        assertEquals(60, CouponText.length(kept))
        assertInvalid { sixtyOne.normalized() }
    }

    @DisplayName("공백과 U+00A0 만 있는 이름은 길이 0 으로 보고 거절한다")
    @Test
    fun blankNameIsInvalid() {
        // given
        val draft = draft(name = " \u00A0 ")

        // when / then
        assertInvalid { draft.normalized() }
    }

    @DisplayName("안내 문구는 코드 포인트 500개까지 받고 501개는 거절한다")
    @Test
    fun guideLength() {
        // given
        val ok = draft(guide = "😀".repeat(500))
        val over = draft(guide = "😀".repeat(501))

        // when
        val kept = ok.normalized().guideText

        // then
        assertEquals(500, CouponText.length(kept))
        assertInvalid { over.normalized() }
    }

    @DisplayName("지정 상품은 1개부터 100개까지 받는다")
    @ParameterizedTest(name = "{0}개 허용={1}")
    @CsvSource("0, false", "1, true", "100, true", "101, false")
    fun selectedProductCount(
        count: Int,
        allowed: Boolean,
    ) {
        // given
        val draft = draft(scope = CouponProductScope.SELECTED, products = (1..count.toLong()).toSet())

        // when / then
        check(allowed) { draft.normalized() }
    }

    @DisplayName("전체 상품 쿠폰에 상품 목록을 함께 보내면 거절한다")
    @Test
    fun allScopeWithProductsIsInvalid() {
        // given
        val draft = draft(scope = CouponProductScope.ALL, products = setOf(1L))

        // when / then
        assertInvalid { draft.normalized() }
    }

    @DisplayName("발급 뒤 사용 일수는 1~365 일만 받는다")
    @ParameterizedTest(name = "{0}일 허용={1}")
    @CsvSource("0, false", "1, true", "365, true", "366, false")
    fun validDaysRange(
        days: Int,
        allowed: Boolean,
    ) {
        // given
        val draft = draft(validDays = days)

        // when / then
        check(allowed) { draft.normalized() }
    }

    @DisplayName("고정 기한과 발급 뒤 일수는 둘 중 하나만 정한다")
    @Test
    fun validityNeedsExactlyOne() {
        // given
        val both = draft(validDays = 7, validUntil = START.plusDays(30))
        val none = draft(validDays = null, validUntil = null)

        // when / then
        assertInvalid { both.normalized() }
        assertInvalid { none.normalized() }
    }

    @DisplayName("회원당 발급 수는 1~10, 총 발급 수는 1~1,000,000 만 받는다")
    @ParameterizedTest(name = "회원당 {0} 총 {1} 허용={2}")
    @CsvSource(
        "0, 100, false",
        "1, 100, true",
        "10, 100, true",
        "11, 100, false",
        "1, 0, false",
        "1, 1, true",
        "1, 1000000, true",
        "1, 1000001, false",
    )
    fun limits(
        perUser: Int,
        total: Int,
        allowed: Boolean,
    ) {
        // given
        val draft = draft(perUser = perUser, total = total)

        // when / then
        check(allowed) { draft.normalized() }
    }

    @DisplayName("발급 끝 시각이 시작 시각과 같으면 거절한다")
    @Test
    fun issuePeriodMustMoveForward() {
        // given
        val draft = draft(ends = START)

        // when / then
        assertInvalid { draft.normalized() }
    }

    private fun check(
        allowed: Boolean,
        action: () -> Unit,
    ) {
        if (allowed) action() else assertInvalid(action)
    }

    private fun assertInvalid(action: () -> Unit) {
        val error = assertThrows<CustomException> { action() }
        assertEquals(CouponExceptionType.INVALID, error.getExceptionType())
    }

    @Suppress("LongParameterList")
    private fun draft(
        name: String = "할인 쿠폰",
        guide: String = "",
        scope: CouponProductScope = CouponProductScope.ALL,
        products: Set<Long> = emptySet(),
        validDays: Int? = 7,
        validUntil: LocalDateTime? = null,
        perUser: Int = 1,
        total: Int? = 100,
        ends: LocalDateTime = START.plusDays(10),
    ): CouponDraft =
        CouponDraft(
            name = name,
            guideText = guide,
            policy = CouponPolicy(CouponDiscountType.FIXED_AMOUNT, 1000, null, null),
            productScope = scope,
            productIds = products,
            issueMode = CouponIssueMode.CLAIM,
            issueStartsAt = START,
            issueEndsAt = ends,
            validUntil = validUntil,
            validDays = validDays,
            perUserLimit = perUser,
            totalLimit = total,
        )

    companion object {
        private val START: LocalDateTime = LocalDateTime.of(2026, 12, 20, 10, 0)
    }
}
