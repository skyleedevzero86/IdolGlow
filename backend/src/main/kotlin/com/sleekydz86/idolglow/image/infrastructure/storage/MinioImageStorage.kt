package com.sleekydz86.idolglow.image.infrastructure.storage

import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorage
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorageUnavailableException
import com.sleekydz86.idolglow.image.domain.domainservice.StoredImage
import io.minio.MinioClient
import io.minio.PutObjectArgs
import io.minio.RemoveObjectArgs
import io.minio.errors.MinioException
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.GeneralSecurityException

@Component
class MinioImageStorage(
    private val minioClientProvider: ObjectProvider<MinioClient>,
    private val properties: MinioStorageProperties,
    private val storageMetrics: StorageMetrics,
) : ImageStorage {
    override fun store(
        key: String,
        content: ByteArray,
        contentType: String,
    ): StoredImage {
        require(key.isNotBlank()) { "저장 키는 비어 있을 수 없습니다." }
        require(content.isNotEmpty()) { "이미지 내용은 비어 있을 수 없습니다." }
        val client = clientOrThrow()
        call("올리기", StorageMetrics.UPLOAD, key) {
            ByteArrayInputStream(content).use { stream ->
                client.putObject(
                    PutObjectArgs
                        .builder()
                        .bucket(properties.bucket)
                        .`object`(key)
                        .stream(stream, content.size.toLong(), -1)
                        .contentType(contentType)
                        .build(),
                )
            }
        }
        return StoredImage(url = "${properties.publicBaseUrl.trimEnd('/')}/$key", fileSize = content.size.toLong())
    }

    override fun delete(key: String) {
        val client = clientOrThrow()
        call("지우기", StorageMetrics.DELETE, key) {
            client.removeObject(
                RemoveObjectArgs
                    .builder()
                    .bucket(properties.bucket)
                    .`object`(key)
                    .build(),
            )
        }
    }

    private fun clientOrThrow(): MinioClient {
        if (!properties.enabled) throw ImageStorageUnavailableException("MinIO 저장소가 꺼져 있습니다.")
        return minioClientProvider.getIfAvailable()
            ?: throw ImageStorageUnavailableException("MinIO 클라이언트가 준비되지 않았습니다.")
    }

    private fun call(
        action: String,
        operation: String,
        key: String,
        block: () -> Unit,
    ) {
        val failure = runCatching { storageMetrics.recorded(operation, block) }.exceptionOrNull() ?: return
        if (failure is MinioException || failure is IOException || failure is GeneralSecurityException) {
            throw ImageStorageUnavailableException("MinIO 이미지 $action 실패 key=$key", failure)
        }
        throw failure
    }
}
