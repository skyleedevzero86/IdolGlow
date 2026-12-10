package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveCourseResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetailRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class ArchiveCourseQueryService(
    private val idolglowIssueRepository: IdolGlowIssueRepository,
    private val idolglowArticleRepository: IdolGlowArticleRepository,
    private val archiveCourseDetailRepository: ArchiveCourseDetailRepository,
) {
    fun findPublishedCourse(
        issueSlug: String,
        articleSlug: String,
    ): ArchiveCourseResponse {
        val articleId =
            publishedArticleId(issueSlug, articleSlug)
                ?: throw CustomException(ArchiveExceptionType.ARTICLE_NOT_FOUND)
        val detail =
            archiveCourseDetailRepository.findByArticleId(articleId)
                ?: throw CustomException(ArchiveExceptionType.COURSE_NOT_FOUND)
        return ArchiveCourseResponse.from(detail)
    }

    private fun publishedArticleId(
        issueSlug: String,
        articleSlug: String,
    ): Long? {
        val today = LocalDate.now(IdolGlowDateTimes.ZONE)
        val issue = idolglowIssueRepository.findBySlug(issueSlug)?.takeIf { it.isPublishedOn(today) }
        return issue?.let { idolglowArticleRepository.findByIssueIdAndSlug(it.id, articleSlug)?.id }
    }
}
