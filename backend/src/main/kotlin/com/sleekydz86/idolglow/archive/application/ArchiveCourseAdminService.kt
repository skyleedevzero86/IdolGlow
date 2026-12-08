package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveCourseResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetail
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetailRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDraft
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArticleChangeTracker
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArticleChangedEvent
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveSubMenu
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class ArchiveCourseAdminService(
    private val idolglowIssueRepository: IdolGlowIssueRepository,
    private val idolglowArticleRepository: IdolGlowArticleRepository,
    private val archiveCourseDetailRepository: ArchiveCourseDetailRepository,
    private val idolGlowArticleChangeTracker: IdolGlowArticleChangeTracker,
    private val adminAuditService: AdminAuditService,
) {
    fun findCourse(
        issueSlug: String,
        articleSlug: String,
    ): ArchiveCourseResponse {
        val article = getArticle(issueSlug, articleSlug)
        val detail =
            archiveCourseDetailRepository.findByArticleId(article.id)
                ?: throw CustomException(ArchiveExceptionType.COURSE_NOT_FOUND)
        return ArchiveCourseResponse.from(detail)
    }

    @Transactional
    fun putCourse(
        issueSlug: String,
        articleSlug: String,
        draft: ArchiveCourseDraft,
    ): ArchiveCourseResponse {
        val article = getArticleForUpdate(issueSlug, articleSlug)
        if (article.archiveSubMenu != ArchiveSubMenu.GLOW_RECOMMENDED_COURSE) {
            throw CustomException(ArchiveExceptionType.COURSE_NOT_ALLOWED)
        }
        val existing = archiveCourseDetailRepository.findByArticleId(article.id)
        val detail = existing ?: archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft))
        val changed = existing == null || detail.update(draft)
        if (changed) recordChange(PUT_ACTION, issueSlug, article)
        return ArchiveCourseResponse.from(detail)
    }

    @Transactional
    fun removeCourse(
        issueSlug: String,
        articleSlug: String,
    ) {
        val article = getArticleForUpdate(issueSlug, articleSlug)
        val removed = archiveCourseDetailRepository.deleteByArticleId(article.id)
        if (removed == 0) throw CustomException(ArchiveExceptionType.COURSE_NOT_FOUND)
        recordChange(REMOVE_ACTION, issueSlug, article)
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    fun onArticleChanged(event: IdolGlowArticleChangedEvent) {
        if (event.snapshot.subMenu == ArchiveSubMenu.GLOW_RECOMMENDED_COURSE) return
        archiveCourseDetailRepository.deleteByArticleId(event.articleId)
    }

    private fun recordChange(
        actionCode: String,
        issueSlug: String,
        article: IdolGlowArticle,
    ) {
        idolGlowArticleChangeTracker.track(article) { article.touchArchive() }
        adminAuditService.log(
            actionCode = actionCode,
            targetType = "IDOLGLOW_ARTICLE",
            targetId = article.id,
            detail = "issueSlug=$issueSlug, articleSlug=${article.slug}, version=${article.archiveVersion}",
        )
    }

    private fun getArticle(
        issueSlug: String,
        articleSlug: String,
    ): IdolGlowArticle {
        val issue = idolglowIssueRepository.findBySlug(issueSlug) ?: throw notFound()
        return idolglowArticleRepository.findByIssueIdAndSlug(issue.id, articleSlug) ?: throw notFound()
    }

    private fun getArticleForUpdate(
        issueSlug: String,
        articleSlug: String,
    ): IdolGlowArticle {
        val issue = idolglowIssueRepository.findBySlug(issueSlug) ?: throw notFound()
        return idolglowArticleRepository.findByIssueIdAndSlugForUpdate(issue.id, articleSlug) ?: throw notFound()
    }

    private fun notFound(): CustomException = CustomException(ArchiveExceptionType.ARTICLE_NOT_FOUND)

    companion object {
        private const val PUT_ACTION = "ARCHIVE_COURSE_PUT"
        private const val REMOVE_ACTION = "ARCHIVE_COURSE_REMOVE"
    }
}
