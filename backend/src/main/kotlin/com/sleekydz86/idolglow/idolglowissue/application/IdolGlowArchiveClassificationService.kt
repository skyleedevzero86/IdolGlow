package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationResponse
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveClassification
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class IdolGlowArchiveClassificationService(
    private val idolglowIssueRepository: IdolGlowIssueRepository,
    private val idolglowArticleRepository: IdolGlowArticleRepository,
    private val adminAuditService: AdminAuditService,
    private val idolGlowArticleChangeTracker: IdolGlowArticleChangeTracker,
) {
    @Transactional(readOnly = true)
    fun find(
        issueSlug: String,
        articleSlug: String,
    ): ArchiveClassificationResponse = ArchiveClassificationResponse.from(getArticle(issueSlug, articleSlug))

    @Transactional
    fun classify(
        issueSlug: String,
        articleSlug: String,
        command: ArchiveClassificationCommand,
    ): ArchiveClassificationResponse {
        val classification = ArchiveClassification.of(command.group, command.subMenu, command.membersOnly)
        val article = getArticleForUpdate(issueSlug, articleSlug)
        val changed = idolGlowArticleChangeTracker.track(article) { article.classifyArchive(classification) }
        if (changed) audit("IDOLGLOW_ARTICLE_ARCHIVE_CLASSIFY", issueSlug, article)
        return ArchiveClassificationResponse.from(article)
    }

    @Transactional
    fun remove(
        issueSlug: String,
        articleSlug: String,
    ) {
        val article = getArticleForUpdate(issueSlug, articleSlug)
        val changed = idolGlowArticleChangeTracker.track(article) { article.removeFromArchive() }
        if (changed) audit("IDOLGLOW_ARTICLE_ARCHIVE_REMOVE", issueSlug, article)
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

    private fun audit(
        actionCode: String,
        issueSlug: String,
        article: IdolGlowArticle,
    ) {
        adminAuditService.log(
            actionCode = actionCode,
            targetType = "IDOLGLOW_ARTICLE",
            targetId = article.id,
            detail =
                "issueSlug=$issueSlug, articleSlug=${article.slug}, " +
                    "group=${article.archiveGroup?.code}, subMenu=${article.archiveSubMenu?.code}, " +
                    "membersOnly=${article.archiveMembersOnly}",
        )
    }

    private fun notFound(): CustomException = CustomException(ArchiveExceptionType.ARTICLE_NOT_FOUND)
}
