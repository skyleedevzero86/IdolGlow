package com.sleekydz86.idolglow.archive.domain

interface ArchiveSchoolRepository {
    fun save(school: ArchiveSchool): ArchiveSchool

    fun findById(id: Long): ArchiveSchool?

    fun findByIdForUpdate(id: Long): ArchiveSchool?

    fun findPage(
        page: Int,
        size: Int,
    ): List<ArchiveSchool>

    fun count(): Long

    fun findPublishedPage(
        page: Int,
        size: Int,
    ): List<ArchiveSchool>

    fun countPublished(): Long

    fun findPublishedIds(ids: Collection<Long>): Set<Long>

    fun findPublishedAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSchool>

    fun delete(school: ArchiveSchool)
}
