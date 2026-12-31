package com.sleekydz86.idolglow.groundedsearch.infrastructure

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.groundedsearch.domain.RagChunk
import com.sleekydz86.idolglow.groundedsearch.domain.RagSourceType
import jakarta.persistence.EntityManager
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class GroundedArticleVisibility(
    private val entityManager: EntityManager,
) {
    fun visibleOnly(chunks: List<RagChunk>): List<RagChunk> {
        val articleIds = visibleIds(chunks, RagSourceType.IDOLGLOW_ARTICLE, ARTICLE_QUERY)
        val sectionIds = visibleIds(chunks, RagSourceType.IDOLGLOW_SECTION, SECTION_QUERY)
        return chunks.filter { chunk ->
            when (chunk.sourceType) {
                RagSourceType.IDOLGLOW_ARTICLE -> chunk.sourceId in articleIds
                RagSourceType.IDOLGLOW_SECTION -> chunk.sourceId in sectionIds
                RagSourceType.PRODUCT, RagSourceType.OPTION -> true
            }
        }
    }

    private fun visibleIds(
        chunks: List<RagChunk>,
        sourceType: RagSourceType,
        query: String,
    ): Set<Long> {
        val ids = chunks.filter { it.sourceType == sourceType }.map { it.sourceId }
        if (ids.isEmpty()) return emptySet()
        return entityManager
            .createQuery(query, Long::class.javaObjectType)
            .setParameter("ids", ids)
            .setParameter("today", LocalDate.now(IdolGlowDateTimes.ZONE))
            .resultList
            .toSet()
    }

    companion object {
        private const val ARTICLE_QUERY =
            "select a.id from IdolGlowArticle a where a.id in :ids and a.issue.issueDate <= :today"
        private const val SECTION_QUERY =
            "select s.id from IdolGlowArticleSection s where s.id in :ids " +
                "and s.article.issue.issueDate <= :today and s.article.archiveMembersOnly = false"
    }
}
