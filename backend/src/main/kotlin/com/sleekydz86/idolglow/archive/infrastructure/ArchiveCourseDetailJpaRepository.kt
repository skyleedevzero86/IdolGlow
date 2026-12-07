package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetail
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ArchiveCourseDetailJpaRepository : JpaRepository<ArchiveCourseDetail, Long> {
    fun findByArticleId(articleId: Long): ArchiveCourseDetail?

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from ArchiveCourseDetail d where d.articleId = :articleId")
    fun deleteByArticleId(
        @Param("articleId") articleId: Long,
    ): Int
}
