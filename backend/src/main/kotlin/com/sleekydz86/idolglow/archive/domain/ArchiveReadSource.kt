package com.sleekydz86.idolglow.archive.domain

enum class ArchiveReadSource {
    ORIGINAL,
    PROJECTION,
    ;

    companion object {
        fun ofCode(raw: String?): ArchiveReadSource? = entries.firstOrNull { it.name == raw?.trim() }
    }
}
