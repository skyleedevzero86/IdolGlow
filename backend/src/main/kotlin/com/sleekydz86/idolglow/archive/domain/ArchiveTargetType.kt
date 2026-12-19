package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType

enum class ArchiveTargetType(
    val searchable: Boolean,
) {
    ARTICLE(true),
    SCHOOL(true),
    GUIDE_PLACE(false),
    ;

    companion object {
        fun ofSearchCode(code: String?): ArchiveTargetType? {
            if (code == null) return null
            return entries.firstOrNull { it.searchable && it.name == code }
                ?: throw CustomException(ArchiveExceptionType.SEARCH_TARGET_TYPE_INVALID)
        }
    }
}
