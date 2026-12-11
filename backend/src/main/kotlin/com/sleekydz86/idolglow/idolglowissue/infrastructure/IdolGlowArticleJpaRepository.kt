package com.sleekydz86.idolglow.idolglowissue.infrastructure

import com.sleekydz86.idolglow.idolglowissue.domain.ArchivedArticleLink
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface IdolGlowArticleJpaRepository : JpaRepository<IdolGlowArticle, Long> {
    fun findByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle?

    @Query("select a.slug from IdolGlowArticle a where a.issue.id = :issueId order by a.slug")
    fun findSlugsByIssueId(
        @Param("issueId") issueId: Long,
    ): List<String>

    @Query(
        "select new com.sleekydz86.idolglow.idolglowissue.domain.ArchivedArticleLink(" +
            "article.id, article.slug, issue.slug, issue.issueDate) " +
            "from IdolGlowArticle article join article.issue issue " +
            "where article.id in :ids and article.archiveGroup is not null",
    )
    fun findArchivedLinksByIdIn(
        @Param("ids") ids: Collection<Long>,
    ): List<ArchivedArticleLink>

    @Query(
        "select article from IdolGlowArticle article " +
            "where article.archiveGroup is not null and article.id > :afterId order by article.id",
    )
    fun findArchivedAfter(
        @Param("afterId") afterId: Long,
        pageable: Pageable,
    ): List<IdolGlowArticle>

    fun existsByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): Boolean
}
