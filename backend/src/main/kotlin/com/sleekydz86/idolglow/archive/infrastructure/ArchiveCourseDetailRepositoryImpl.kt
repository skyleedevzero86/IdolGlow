package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetail
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetailRepository
import org.springframework.stereotype.Repository

@Repository
class ArchiveCourseDetailRepositoryImpl(
    private val archiveCourseDetailJpaRepository: ArchiveCourseDetailJpaRepository,
) : ArchiveCourseDetailRepository {
    override fun save(detail: ArchiveCourseDetail): ArchiveCourseDetail = archiveCourseDetailJpaRepository.save(detail)

    override fun findByArticleId(articleId: Long): ArchiveCourseDetail? =
        archiveCourseDetailJpaRepository.findByArticleId(articleId)

    override fun deleteByArticleId(articleId: Long): Int = archiveCourseDetailJpaRepository.deleteByArticleId(articleId)
}
