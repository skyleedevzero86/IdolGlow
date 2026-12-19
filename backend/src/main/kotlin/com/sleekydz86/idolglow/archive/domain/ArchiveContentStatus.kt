package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType

enum class ArchiveContentStatus {
    DRAFT,
    PUBLISHED,
    HIDDEN,
    ;

    companion object {
        fun parse(value: String?): ArchiveContentStatus =
            entries.firstOrNull { it.name == value?.trim() }
                ?: throw CustomException(ArchiveExceptionType.CONTENT_STATUS_INVALID)
    }
}
