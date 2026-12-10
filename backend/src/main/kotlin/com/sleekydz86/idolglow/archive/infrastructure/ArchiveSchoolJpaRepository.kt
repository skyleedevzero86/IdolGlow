package com.sleekydz86.idolglow.archive.infrastructure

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

    @Query("select school.id from ArchiveSchool school where school.id in :ids")
    fun findExistingIds(
        @Param("ids") ids: Collection<Long>,
    ): List<Long>

    @Query("select school from ArchiveSchool school where school.id > :afterId order by school.id")
    fun findAfter(
        @Param("afterId") afterId: Long,
        pageable: Pageable,
    ): List<ArchiveSchool>
}
