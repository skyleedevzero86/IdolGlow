package com.sleekydz86.idolglow.image.application

import com.sleekydz86.idolglow.image.domain.Image
import com.sleekydz86.idolglow.image.domain.ImageRepository
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.image.support.InMemoryImageStorage
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.ThreadLocalRandom

@DisplayName("이미지 비동기 저장·삭제 PostgreSQL")
class ImageEventListenerPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var publisher: ImageEventPublisher

    @Autowired private lateinit var imageRepository: ImageRepository

    @Autowired private lateinit var storage: InMemoryImageStorage

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @AfterEach
    fun tearDown() {
        storage.reset()
    }

    @DisplayName("리뷰 비동기 저장에서 이미지가 아닌 파일은 공개 저장소에 올리지 않고 줄도 만들지 않는다")
    @Test
    fun nonImageLeavesNothing() {
        // given
        val reviewId = randomId()
        val content = "not an image".toByteArray()

        // when
        publishCreate(ImageAggregateType.PRODUCT_REVIEW, reviewId, "note.abcdefghijklmnopqrstuvwxyz", content)
        Thread.sleep(SETTLE_MILLIS)

        // then
        assertEquals(0, rows(ImageAggregateType.PRODUCT_REVIEW, reviewId))
        assertTrue(storage.keysStartingWith("catalog/reviews/$reviewId/").isEmpty())
    }

    @DisplayName("R22 옵션 비동기 저장에서 저장소가 실패하면 이미지 줄을 만들지 않는다")
    @Test
    fun storageFailureCreatesNoRow() {
        // given
        val optionId = randomId()
        storage.failAfter(0)

        // when
        publishCreate(ImageAggregateType.OPTION, optionId, "photo.png", png())
        Thread.sleep(SETTLE_MILLIS)

        // then
        assertEquals(0, rows(ImageAggregateType.OPTION, optionId))
    }

    @DisplayName("옵션 비동기 저장이 성공하면 catalog/options 아래에 올리고 줄을 만든다")
    @Test
    fun successStoresUnderCatalog() {
        // given
        val optionId = randomId()

        // when
        publishCreate(ImageAggregateType.OPTION, optionId, "photo.png", png())
        Thread.sleep(SETTLE_MILLIS)

        // then
        assertEquals(1, rows(ImageAggregateType.OPTION, optionId))
        assertEquals(1, storage.keysStartingWith("catalog/options/$optionId/").size)
    }

    @DisplayName("R17·R23 상품 이미지를 모두 지우면 catalog 파일도 지우고 예전 주소 줄의 파일은 건드리지 않는다")
    @Test
    fun deleteRemovesCatalogFiles() {
        // given
        val productId = randomId()
        val key = "catalog/products/$productId/a.png"
        storage.store(key, png(), "image/png")
        saveRow(productId, key, "${InMemoryImageStorage.PUBLIC_BASE}/$key")
        saveRow(productId, "legacy-$productId.png", "file:///C:/legacy-$productId.png")

        // when
        transactionTemplate.executeWithoutResult {
            publisher.publishDelete(ImageAggregateType.PRODUCT, productId)
        }
        Thread.sleep(SETTLE_MILLIS)

        // then
        assertEquals(0, rows(ImageAggregateType.PRODUCT, productId))
        assertFalse(storage.contains(key))
    }

    private fun publishCreate(
        type: ImageAggregateType,
        aggregateId: Long,
        name: String,
        content: ByteArray,
    ) {
        transactionTemplate.executeWithoutResult {
            publisher.publishCreate(type, aggregateId, name, content)
        }
    }

    private fun saveRow(
        productId: Long,
        key: String,
        url: String,
    ) {
        imageRepository.save(
            Image.ofStored(ImageAggregateType.PRODUCT, productId, "a.png", key, url, PNG_SIZE.toLong(), 0),
        )
    }

    private fun rows(
        type: ImageAggregateType,
        aggregateId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from images where aggregate_type = ? and aggregate_id = ?",
            Int::class.java,
            type.name,
            aggregateId,
        )!!

    private fun png(): ByteArray =
        ByteArray(PNG_SIZE).also { bytes ->
            intArrayOf(0x89, 0x50, 0x4E, 0x47).forEachIndexed { index, value -> bytes[index] = value.toByte() }
        }

    private fun randomId(): Long = ThreadLocalRandom.current().nextLong(ID_BASE, ID_BASE * 2)

    private companion object {
        const val SETTLE_MILLIS = 1_500L
        const val PNG_SIZE = 32
        const val ID_BASE = 800_000_000L
    }
}
