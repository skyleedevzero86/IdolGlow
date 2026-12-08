package com.sleekydz86.idolglow.idolglowissue.infrastructure

import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock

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

    fun existsByIssueIdAndSlug(
        issueId: Long,
        slug: String,
    ): Boolean
}
