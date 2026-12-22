package com.sleekydz86.idolglow.image.infrastructure.storage

import com.sleekydz86.idolglow.global.config.MinioBucketInitializer
import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorageUnavailableException
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.minio.MinioClient
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider

@DisplayName("MinIO 이미지 저장소와 공개 정책")
class MinioImageStorageTest {
    @DisplayName("MinIO 를 끈 설정이면 올리기와 지우기 모두 저장소 불가 예외다")
    @Test
    fun disabledStorageIsUnavailable() {
        // given
        val provider = mockk<ObjectProvider<MinioClient>>()
        every { provider.getIfAvailable() } returns null
        val properties = MinioStorageProperties(enabled = false, bucket = "b")
        val storage = MinioImageStorage(provider, properties, StorageMetrics(SimpleMeterRegistry()))

        // when
        val store =
            assertThrows(ImageStorageUnavailableException::class.java) {
                storage.store("catalog/x.png", byteArrayOf(1), "image/png")
            }
        val delete = assertThrows(ImageStorageUnavailableException::class.java) { storage.delete("catalog/x.png") }

        // then
        assertTrue(store.message.orEmpty().contains("꺼져"))
        assertTrue(delete.message.orEmpty().contains("꺼져"))
    }

    @DisplayName("MinIO 를 켰는데 클라이언트가 없으면 저장소 불가 예외다")
    @Test
    fun missingClientIsUnavailable() {
        // given
        val provider = mockk<ObjectProvider<MinioClient>>()
        every { provider.getIfAvailable() } returns null
        val properties = MinioStorageProperties(enabled = true, bucket = "b")
        val storage = MinioImageStorage(provider, properties, StorageMetrics(SimpleMeterRegistry()))

        // when
        val error = assertThrows(ImageStorageUnavailableException::class.java) { storage.delete("catalog/x.png") }

        // then
        assertTrue(error.message.orEmpty().contains("클라이언트"))
    }

    @DisplayName("카탈로그만 공개하면 정책은 catalog/* 하나만 열고 다른 앞머리는 열지 않는다")
    @Test
    fun policyOpensOnlyCatalog() {
        // given
        val initializer = MinioBucketInitializer(mockk(), MinioStorageProperties(bucket = "shop"))

        // when
        val policy =
            initializer.publicReadPolicyJson("shop", allowProfiles = false, allowIdolGlow = false, allowCatalog = true)

        // then
        assertTrue(policy.contains("arn:aws:s3:::shop/catalog/*"))
        assertFalse(policy.contains("profiles/"))
        assertFalse(policy.contains("idolglow/"))
        assertFalse(policy.contains("arn:aws:s3:::shop/*"))
    }
}
