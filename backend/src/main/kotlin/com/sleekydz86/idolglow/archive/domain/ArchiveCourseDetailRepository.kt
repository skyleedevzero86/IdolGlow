package com.sleekydz86.idolglow.archive.domain

interface ArchiveCourseDetailRepository {
    fun save(detail: ArchiveCourseDetail): ArchiveCourseDetail

    fun findByArticleId(articleId: Long): ArchiveCourseDetail?

    fun deleteByArticleId(articleId: Long): Int
}
