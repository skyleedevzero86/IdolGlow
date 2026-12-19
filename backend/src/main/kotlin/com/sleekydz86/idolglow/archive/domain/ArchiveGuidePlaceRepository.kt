package com.sleekydz86.idolglow.archive.domain

interface ArchiveGuidePlaceRepository {
    fun save(place: ArchiveGuidePlace): ArchiveGuidePlace

    fun findById(id: Long): ArchiveGuidePlace?

    fun findByIdForUpdate(id: Long): ArchiveGuidePlace?

    fun findByKindAndCodeForUpdate(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): ArchiveGuidePlace?

    fun findByKind(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlace>

    fun findPublishedByKind(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlace>

    fun findPublishedByIdIn(ids: Collection<Long>): List<ArchiveGuidePlace>

    fun findByKindAndCode(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): ArchiveGuidePlace?

    fun existsByKindAndCode(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): Boolean

    fun existsByKindAndParentCode(
        kind: ArchiveGuidePlaceKind,
        parentCode: String,
    ): Boolean

    fun delete(place: ArchiveGuidePlace)
}
