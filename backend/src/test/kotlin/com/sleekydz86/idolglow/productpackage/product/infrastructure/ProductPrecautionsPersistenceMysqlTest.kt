package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductPrecautions
import com.sleekydz86.idolglow.productpackage.product.domain.changePrecautions
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("상품 주의사항 저장 (MySQL)")
class ProductPrecautionsPersistenceMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("P-3·P-4 코드 포인트 2000자 주의사항을 MySQL 에 저장하고 다시 읽으면 같다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun storesMaxLengthAsIs(unit: String) {
        // given
        val text = "첫 줄\n" + unit.repeat(ProductPrecautions.MAX_LENGTH - 4)
        val product = Product(name = "MySQL 주의사항", description = "저장")
        product.changePrecautions(text)

        // when
        val saved = productJpaRepository.saveAndFlush(product)
        val stored =
            jdbcTemplate.queryForObject("select precautions from products where id = ?", String::class.java, saved.id)

        // then
        assertEquals(text, stored)
        assertEquals(ProductPrecautions.MAX_LENGTH, stored?.codePointCount(0, stored.length))
    }
}
