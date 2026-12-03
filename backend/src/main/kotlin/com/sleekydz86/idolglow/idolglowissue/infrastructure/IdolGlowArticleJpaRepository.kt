package com.sleekydz86.idolglow.idolglowissue.infrastructure

import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import org.springframework.data.jpa.repository.JpaRepository

interface IdolGlowArticleJpaRepository : JpaRepository<IdolGlowArticle, Long> {
    fun findByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): IdolGlowArticle?

    fun existsByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): Boolean
}
