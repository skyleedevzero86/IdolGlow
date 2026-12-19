package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ArchiveSchoolJpaRepository : JpaRepository<ArchiveSchool, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select school from ArchiveSchool school where school.id = :id")
    fun findLockedById(
        @Param("id") id: Long,
    ): ArchiveSchool?

    @Query("select school.id from ArchiveSchool school where school.id in :ids and school.status = :status")
    fun findIdsByStatus(
        @Param("ids") ids: Collection<Long>,
        @Param("status") status: ArchiveContentStatus,
    ): List<Long>

    @Query(
        "select school from ArchiveSchool school " +
            "where school.id > :afterId and school.status = :status order by school.id",
    )
    fun findAfterByStatus(
        @Param("afterId") afterId: Long,
        @Param("status") status: ArchiveContentStatus,
        pageable: Pageable,
    ): List<ArchiveSchool>

    fun findByStatus(
        status: ArchiveContentStatus,
        pageable: Pageable,
    ): List<ArchiveSchool>

    fun countByStatus(status: ArchiveContentStatus): Long
}
