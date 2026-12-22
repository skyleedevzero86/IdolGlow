package com.sleekydz86.idolglow.global.infrastructure.exception.storage

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class StorageExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    DISABLED("STORAGE_DISABLED", "파일 저장소가 꺼져 있습니다.", UNAVAILABLE),
    FAILED("STORAGE_RECONCILE_FAILED", "파일 저장소 목록을 읽지 못했습니다. 잠시 뒤 다시 시도해 주세요.", UNAVAILABLE),
}

private const val UNAVAILABLE = 503
