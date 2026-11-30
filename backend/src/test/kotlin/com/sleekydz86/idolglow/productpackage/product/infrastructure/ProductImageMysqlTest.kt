package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.application.ProductImageCommandService
import com.sleekydz86.idolglow.productpackage.product.application.ProductImageQueryService
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageUpload
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@DisplayName("상품 이미지 (MySQL)")
class ProductImageMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var commandService: ProductImageCommandService

    @Autowired private lateinit var queryService: ProductImageQueryService

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @DisplayName("R6 MySQL 에서도 이모지·한중일 255 코드 포인트 원본 이름을 그대로 저장하고 읽는다")
    @Test
    fun longNameRoundTrip() {
        // given
        val productId = product()
        val name = "가😀あ中".repeat(64)
        val expected = name.substring(0, name.offsetByCodePoints(0, 255))
        val existing = queryService.list(productId)
        val before = existing.map { it.id }.toSet()

        // when
        commandService.upload(productId, listOf(ProductImageUpload(png(), name)))

        // then
        val stored = queryService.list(productId).single { it.id !in before }
        assertEquals(expected, stored.originalFilename)
        assertEquals((existing.maxOfOrNull { it.sortOrder } ?: -1) + 1, stored.sortOrder)
    }

    private fun png(): ByteArray =
        ByteArray(SIZE).also { bytes ->
            intArrayOf(0x89, 0x50, 0x4E, 0x47).forEachIndexed { index, value -> bytes[index] = value.toByte() }
        }

    private fun product(): Long =
        productCommandRepository
            .save(
                Product.createWithTimeSlots(
                    name = "이미지MySQL${UUID.randomUUID().toString().take(6)}",
                    description = "설명",
                    basePrice = BigDecimal("10000"),
                    options = emptyList(),
                    tagNames = emptyList(),
                    slotStartDate = LocalDate.now().plusDays(3),
                    slotEndDate = LocalDate.now().plusDays(3),
                    slotEndTime = LocalTime.of(11, 0),
                ),
            ).id

    private companion object {
        const val SIZE = 32
    }
}
