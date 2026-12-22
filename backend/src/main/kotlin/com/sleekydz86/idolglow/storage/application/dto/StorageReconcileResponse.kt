package com.sleekydz86.idolglow.storage.application.dto

import com.sleekydz86.idolglow.storage.domain.StorageDrift
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "파일 저장소와 DB 참조 대조 결과. 대상 키는 유형마다 최대 20개")
data class StorageReconcileResponse(
    @field:Schema(description = "버킷 이름")
    val bucket: String,
    @field:Schema(description = "버킷의 객체 수")
    val objectCount: Int,
    @field:Schema(description = "DB 가 가리키는 서로 다른 키 수")
    val referenceCount: Int,
    @field:Schema(description = "DB 는 가리키는데 파일이 없는 수")
    val missing: Int,
    @field:Schema(description = "파일은 있는데 DB 가 가리키지 않는 수. 자동으로 지우지 않음")
    val unreferenced: Int,
    @field:Schema(description = "유형별 대상 키. missing, unreferenced")
    val samples: Map<String, List<String>>,
) {
    companion object {
        const val KIND_MISSING: String = "missing"
        const val KIND_UNREFERENCED: String = "unreferenced"
        private const val SAMPLE_LIMIT: Int = 20

        fun of(
            bucket: String,
            drift: StorageDrift,
        ): StorageReconcileResponse =
            StorageReconcileResponse(
                bucket = bucket,
                objectCount = drift.objectCount,
                referenceCount = drift.referenceCount,
                missing = drift.missing.size,
                unreferenced = drift.unreferenced.size,
                samples =
                    mapOf(
                        KIND_MISSING to drift.missing.take(SAMPLE_LIMIT),
                        KIND_UNREFERENCED to drift.unreferenced.take(SAMPLE_LIMIT),
                    ),
            )
    }
}
