package com.sleekydz86.idolglow.translation.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.changePrecautions
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.SourceContent
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@DisplayName("상품 번역 원문 PostgreSQL")
class ProductTranslationSourcePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var sourcePort: TranslationSourcePort

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Test
    @DisplayName("P-15 주의사항이 없는 상품은 원문 칸과 지문이 이름·설명만 쓰던 때와 같다")
    fun noPrecautionsKeepsOldHash() {
        // given
        val product = productJpaRepository.saveAndFlush(Product(name = "야경 투어", description = "남산 2시간"))
        val key = product.id.toString()
        val oldFields = mapOf("name" to "야경 투어", "description" to "남산 2시간")
        val before = SourceContent(TranslationContentType.PRODUCT, key, oldFields, true)

        // when
        val source = sourcePort.load(TranslationContentType.PRODUCT, key)

        // then
        assertEquals(setOf("name", "description"), source?.fields?.keys)
        assertEquals(before.hash(), source?.hash())
    }

    @Test
    @DisplayName("P-14·P-15 주의사항을 넣은 상품은 원문에 주의사항 칸이 생기고 지문이 바뀐다")
    fun precautionsJoinSourceAndChangeHash() {
        // given
        val product = Product(name = "야경 투어", description = "남산 2시간")
        val saved = productJpaRepository.saveAndFlush(product)
        val key = saved.id.toString()
        val before = sourcePort.load(TranslationContentType.PRODUCT, key)?.hash()
        saved.changePrecautions("우천 시 취소")
        productJpaRepository.saveAndFlush(saved)

        // when
        val source = sourcePort.load(TranslationContentType.PRODUCT, key)

        // then
        assertEquals("우천 시 취소", source?.fields?.get("precautions"))
        assertNotEquals(before, source?.hash())
    }
}
