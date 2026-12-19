package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ArchiveGuidePlaceJpaRepository : JpaRepository<ArchiveGuidePlace, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select place from ArchiveGuidePlace place where place.id = :id")
    fun findLockedById(
        @Param("id") id: Long,
    ): ArchiveGuidePlace?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select place from ArchiveGuidePlace place where place.kind = :kind and place.code = :code")
    fun findLockedByKindAndCode(
        @Param("kind") kind: ArchiveGuidePlaceKind,
        @Param("code") code: String,
    ): ArchiveGuidePlace?

    fun findByKindOrderByDisplayOrderAscIdAsc(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlace>

    fun findByKindAndStatusOrderByDisplayOrderAscIdAsc(
        kind: ArchiveGuidePlaceKind,
        status: ArchiveContentStatus,
    ): List<ArchiveGuidePlace>

    fun findByIdInAndStatus(
        ids: Collection<Long>,
        status: ArchiveContentStatus,
    ): List<ArchiveGuidePlace>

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
}
