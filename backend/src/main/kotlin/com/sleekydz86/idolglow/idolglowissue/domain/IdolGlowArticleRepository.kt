package com.sleekydz86.idolglow.idolglowissue.domain

interface IdolGlowArticleRepository {
    fun findByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle?

    fun findByIssueIdAndSlugForUpdate(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle?

    fun findSlugsByIssueId(issueId: Long): List<String>

    fun findArchivedLinksByIdIn(ids: Collection<Long>): List<ArchivedArticleLink>

    fun findArchivedAfter(
        afterId: Long,
        limit: Int,
    ): List<IdolGlowArticle>

    fun save(article: IdolGlowArticle): IdolGlowArticle

    fun delete(article: IdolGlowArticle)
}
