package com.sleekydz86.idolglow.storage.application

import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.storage.StorageExceptionType
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.storage.application.dto.StorageReconcileResponse
import com.sleekydz86.idolglow.storage.application.port.out.StorageObjectPort
import com.sleekydz86.idolglow.storage.application.port.out.StorageReferencePort
import com.sleekydz86.idolglow.storage.domain.StorageDrift
import com.sleekydz86.idolglow.storage.domain.StorageObject
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

@Service
class StorageReconcileService(
    private val storageObjectPort: StorageObjectPort,
    private val storageReferencePort: StorageReferencePort,
    private val properties: MinioStorageProperties,
    private val storageMetrics: StorageMetrics,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun reconcile(): StorageReconcileResponse {
        if (!properties.enabled || properties.bucket.isBlank()) throw CustomException(StorageExceptionType.DISABLED)
        val objects =
            try {
                storageObjectPort.list(properties.bucket)
            } catch (e: IllegalStateException) {
                storageMetrics.up(false)
                log.warn("파일 저장소 목록 읽기 실패 bucket={}", properties.bucket, e)
                throw CustomException(StorageExceptionType.FAILED)
            }
        val drift = StorageDrift.between(objects, storageReferencePort.referencedKeys(properties.bucket))
        record(objects, drift)
        return StorageReconcileResponse.of(properties.bucket, drift)
    }

    @Scheduled(
        fixedDelayString = "\${app.storage.metrics.refresh-ms:300000}",
        initialDelayString = "\${app.storage.metrics.initial-delay-ms:60000}",
    )
    fun refreshMetrics() {
        if (!properties.enabled || properties.bucket.isBlank()) return
        try {
            reconcile()
        } catch (e: CustomException) {
            log.warn("파일 저장소 지표 계산 실패 bucket={} errorCode={}", properties.bucket, e.getExceptionType().errorCode)
        }
    }

    private fun record(
        objects: List<StorageObject>,
        drift: StorageDrift,
    ) {
        storageMetrics.up(true)
        storageMetrics.usage(
            objects.groupBy { it.prefix }.mapValues { (_, items) -> items.size.toLong() to items.sumOf { it.size } },
        )
        storageMetrics.mismatch(StorageReconcileResponse.KIND_MISSING, drift.missing.size)
        storageMetrics.mismatch(StorageReconcileResponse.KIND_UNREFERENCED, drift.unreferenced.size)
    }
}
