package com.sleekydz86.idolglow.idolglowissue.infrastructure

import com.sleekydz86.idolglow.idolglowissue.domain.ArchivedArticleLink
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Repository

@Repository
class IdolGlowArticleRepositoryImpl(
    private val idolglowArticleJpaRepository: IdolGlowArticleJpaRepository,
) : IdolGlowArticleRepository {
    override fun findByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle? = idolglowArticleJpaRepository.findByIssueIdAndSlug(issueId, slug)

    override fun findByIssueIdAndSlugForUpdate(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle? = idolglowArticleJpaRepository.findLockedByIssueIdAndSlug(issueId, slug)

    override fun findSlugsByIssueId(issueId: Long): List<String> =
        idolglowArticleJpaRepository.findSlugsByIssueId(issueId)

    override fun findArchivedLinksByIdIn(ids: Collection<Long>): List<ArchivedArticleLink> =
        if (ids.isEmpty()) emptyList() else idolglowArticleJpaRepository.findArchivedLinksByIdIn(ids)

    override fun findArchivedAfter(
        afterId: Long,
        limit: Int,
    ): List<IdolGlowArticle> = idolglowArticleJpaRepository.findArchivedAfter(afterId, PageRequest.of(0, limit))

    override fun save(article: IdolGlowArticle): IdolGlowArticle = idolglowArticleJpaRepository.save(article)

    override fun delete(article: IdolGlowArticle) {
        idolglowArticleJpaRepository.delete(article)
    }
}
