package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository

@Repository
class ArchiveGuidePlaceRepositoryImpl(
    private val archiveGuidePlaceJpaRepository: ArchiveGuidePlaceJpaRepository,
) : ArchiveGuidePlaceRepository {
    override fun save(place: ArchiveGuidePlace): ArchiveGuidePlace = archiveGuidePlaceJpaRepository.saveAndFlush(place)

    override fun findById(id: Long): ArchiveGuidePlace? = archiveGuidePlaceJpaRepository.findByIdOrNull(id)

    override fun findByIdForUpdate(id: Long): ArchiveGuidePlace? = archiveGuidePlaceJpaRepository.findLockedById(id)

    override fun findByKindAndCodeForUpdate(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): ArchiveGuidePlace? = archiveGuidePlaceJpaRepository.findLockedByKindAndCode(kind, code)

    override fun findByKind(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlace> =
        archiveGuidePlaceJpaRepository.findByKindOrderByDisplayOrderAscIdAsc(kind)

    override fun findPublishedByKind(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlace> =
        archiveGuidePlaceJpaRepository.findByKindAndStatusOrderByDisplayOrderAscIdAsc(
            kind,
            ArchiveContentStatus.PUBLISHED,
        )

    override fun findPublishedByIdIn(ids: Collection<Long>): List<ArchiveGuidePlace> =
        if (ids.isEmpty()) {
            emptyList()
        } else {
            archiveGuidePlaceJpaRepository.findByIdInAndStatus(ids, ArchiveContentStatus.PUBLISHED)
        }

    override fun findByKindAndCode(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): ArchiveGuidePlace? = archiveGuidePlaceJpaRepository.findByKindAndCode(kind, code)

    override fun existsByKindAndCode(
        kind: ArchiveGuidePlaceKind,
        code: String,
    ): Boolean = archiveGuidePlaceJpaRepository.existsByKindAndCode(kind, code)

    override fun existsByKindAndParentCode(
        kind: ArchiveGuidePlaceKind,
        parentCode: String,
    ): Boolean = archiveGuidePlaceJpaRepository.existsByKindAndParentCode(kind, parentCode)

    override fun delete(place: ArchiveGuidePlace) {
        archiveGuidePlaceJpaRepository.delete(place)
    }
}
