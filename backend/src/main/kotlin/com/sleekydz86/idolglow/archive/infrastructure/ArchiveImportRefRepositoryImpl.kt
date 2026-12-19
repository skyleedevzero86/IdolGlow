package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveImportRef
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRefRepository
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

interface ArchiveImportRefJpaRepository : JpaRepository<ArchiveImportRef, Long> {
    fun findBySourceSystemOrderByIdAsc(sourceSystem: String): List<ArchiveImportRef>
}

@Repository
class ArchiveImportRefRepositoryImpl(
    private val archiveImportRefJpaRepository: ArchiveImportRefJpaRepository,
) : ArchiveImportRefRepository {
    override fun save(ref: ArchiveImportRef): ArchiveImportRef = archiveImportRefJpaRepository.saveAndFlush(ref)

    override fun findBySource(sourceSystem: String): List<ArchiveImportRef> =
        archiveImportRefJpaRepository.findBySourceSystemOrderByIdAsc(sourceSystem)

    override fun delete(ref: ArchiveImportRef) {
        archiveImportRefJpaRepository.delete(ref)
    }
}
