package com.sleekydz86.idolglow.productpackage.product.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("상품 주의사항 규칙")
class ProductPrecautionsTest {
    @DisplayName("P-3 코드 포인트 2000자는 받는다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun acceptsMaxLength(unit: String) {
        // given
        val text = unit.repeat(ProductPrecautions.MAX_LENGTH)

        // when
        val precautions = ProductPrecautions.of(text)

        // then
        assertEquals(text, precautions?.text)
    }

    @DisplayName("P-3 코드 포인트 2001자는 거절한다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun rejectsOverMaxLength(unit: String) {
        // given
        val text = unit.repeat(ProductPrecautions.MAX_LENGTH + 1)

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { ProductPrecautions.of(text) }

        // then
        assertEquals("주의사항은 2000자 이하여야 합니다. length=2001", error.message)
    }

    @Test
    @DisplayName("P-2·P-3 앞뒤 공백은 지운 뒤 길이를 센다")
    fun trimsBeforeCounting() {
        // given
        val raw = "  \n" + "가".repeat(ProductPrecautions.MAX_LENGTH) + "\n "

        // when
        val precautions = ProductPrecautions.of(raw)

        // then
        assertEquals("가".repeat(ProductPrecautions.MAX_LENGTH), precautions?.text)
    }

    @Test
    @DisplayName("P-4 안쪽 줄 바꿈은 그대로 둔다")
    fun keepsInnerLineBreaks() {
        // given
        val raw = "  첫 줄\n\n둘째 줄  "

        // when
        val precautions = ProductPrecautions.of(raw)

        // then
        assertEquals("첫 줄\n\n둘째 줄", precautions?.text)
    }

    @DisplayName("P-2 비었거나 공백만 있으면 주의사항 없음이다")
    @ParameterizedTest
    @ValueSource(strings = ["", " ", "\n\t", " ", "  \n "])
    fun blankBecomesNull(raw: String) {
        // given
        val product = Product(name = "상품", description = "설명")
        product.changePrecautions("이전 주의사항")

        // when
        product.changePrecautions(raw)

        // then
        assertNull(product.precautions)
    }

    @Test
    @DisplayName("P-8 null 이면 주의사항을 지운다")
    fun nullClears() {
        // given
        val product = Product(name = "상품", description = "설명")
        product.changePrecautions("이전 주의사항")

        // when
        product.changePrecautions(null)

        // then
        assertNull(product.precautions)
    }
}
