package com.sleekydz86.idolglow.storage.infrastructure

import com.sleekydz86.idolglow.storage.application.port.out.StorageObjectPort
import com.sleekydz86.idolglow.storage.domain.StorageObject
import io.minio.ListObjectsArgs
import io.minio.MinioClient
import io.minio.errors.MinioException
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import java.io.IOException
import java.security.GeneralSecurityException

@Component
class MinioStorageObjectAdapter(
    private val minioClientProvider: ObjectProvider<MinioClient>,
) : StorageObjectPort {
    override fun list(bucket: String): List<StorageObject> {
        val client = checkNotNull(minioClientProvider.getIfAvailable()) { "MinIO 클라이언트가 준비되지 않았습니다." }
        val args = ListObjectsArgs.builder().bucket(bucket).recursive(true).build()
        return runCatching {
            client.listObjects(args).map { result ->
                val item = result.get()
                StorageObject(item.objectName(), item.size())
            }
        }.getOrElse { e ->
            if (e is MinioException || e is IOException || e is GeneralSecurityException) {
                throw IllegalStateException("MinIO 객체 목록을 읽지 못했습니다. bucket=$bucket", e)
            }
            throw e
        }
    }
}
