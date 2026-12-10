package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository

@Repository
class ArchiveSchoolRepositoryImpl(
    private val archiveSchoolJpaRepository: ArchiveSchoolJpaRepository,
) : ArchiveSchoolRepository {
    override fun save(school: ArchiveSchool): ArchiveSchool = archiveSchoolJpaRepository.save(school)

    override fun findById(id: Long): ArchiveSchool? = archiveSchoolJpaRepository.findByIdOrNull(id)

    override fun findByIdForUpdate(id: Long): ArchiveSchool? = archiveSchoolJpaRepository.findLockedById(id)

    override fun findPage(
        page: Int,
        size: Int,
    ): List<ArchiveSchool> =
        archiveSchoolJpaRepository
            .findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")))
            .content

    override fun count(): Long = archiveSchoolJpaRepository.count()

    override fun findExistingIds(ids: Collection<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else archiveSchoolJpaRepository.findExistingIds(ids).toSet()

    override fun findAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSchool> = archiveSchoolJpaRepository.findAfter(afterId, PageRequest.of(0, limit))

    override fun delete(school: ArchiveSchool) {
        archiveSchoolJpaRepository.delete(school)
    }
}
