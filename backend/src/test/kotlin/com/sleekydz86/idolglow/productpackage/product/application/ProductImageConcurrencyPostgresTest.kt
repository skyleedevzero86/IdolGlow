package com.sleekydz86.idolglow.productpackage.product.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductImageExceptionType
import com.sleekydz86.idolglow.image.support.InMemoryImageStorage
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageUpload
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("상품 이미지 동시 올리기 PostgreSQL")
class ProductImageConcurrencyPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var commandService: ProductImageCommandService

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var storage: InMemoryImageStorage

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("R9 8장인 상품에 2장씩 두 요청이 겹쳐도 10장을 넘지 않고, 거절된 요청의 파일은 남지 않는다")
    @Test
    fun concurrentUploadsStayWithinLimit() {
        // given
        val productId = product()
        commandService.upload(productId, (1..8).map { upload("base$it.png") })
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)

        // when
        val futures =
            (1..2).map { request ->
                pool.submit<Result<Int>> {
                    start.await()
                    val files = listOf(upload("r$request-a.png"), upload("r$request-b.png"))
                    runCatching { commandService.upload(productId, files).size }
                }
            }
        start.countDown()
        val results = futures.map { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(1, results.count { it.isSuccess })
        val failure = results.single { it.isFailure }.exceptionOrNull()
        assertEquals(
            ProductImageExceptionType.LIMIT_EXCEEDED,
            (failure as? CustomException)?.getExceptionType(),
            "failure=$failure",
        )
        assertEquals(10, rows(productId))
        assertEquals(10, storage.keysStartingWith("catalog/products/$productId/").size)
    }

    private fun upload(name: String): ProductImageUpload =
        ProductImageUpload(
            ByteArray(SIZE).also { bytes ->
                intArrayOf(0x89, 0x50, 0x4E, 0x47).forEachIndexed { index, value -> bytes[index] = value.toByte() }
            },
            name,
        )

    private fun rows(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from images where aggregate_type = 'PRODUCT' and aggregate_id = ?",
            Int::class.java,
            productId,
        )!!

    private fun product(): Long =
        productCommandRepository
            .save(
                Product.createWithTimeSlots(
                    name = "동시${UUID.randomUUID().toString().take(6)}",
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
