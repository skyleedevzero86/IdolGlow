package com.sleekydz86.idolglow.glowcommunity.infrastructure

import com.sleekydz86.idolglow.glowcommunity.application.dto.GlowCommunityPostSearchQuery
import com.sleekydz86.idolglow.glowcommunity.application.dto.GlowCommunityViewer
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import jakarta.persistence.criteria.Predicate
import org.springframework.data.jpa.domain.Specification
import java.util.Locale

object GlowCommunityPostSpecifications {
    private const val ESCAPE = '\\'

    fun search(
        query: GlowCommunityPostSearchQuery,
        viewer: GlowCommunityViewer,
    ): Specification<GlowCommunityPost> =
        Specification { root, criteria, cb ->
            val predicates = mutableListOf<Predicate>(cb.isNull(root.get<Any>("deletedAt")))
            if (!viewer.admin) {
                val author = criteria.subquery(Long::class.java)
                val user = author.from(User::class.java)
                author.select(user.get("id")).where(
                    cb.equal(user.get<Long>("id"), root.get<Long>("userId")),
                    cb.equal(user.get<UserAccountStatus>("accountStatus"), UserAccountStatus.WITHDRAWN),
                )
                predicates += cb.not(cb.exists(author))
                val visible = cb.isFalse(root.get("blinded"))
                predicates +=
                    viewer.userId
                        ?.let { cb.or(visible, cb.equal(root.get<Long>("userId"), it)) }
                        ?: visible
            }
            query.tag?.let { predicates += cb.equal(root.get<Any>("tag"), it) }
            query.keyword?.let { keyword ->
                val pattern = "%${escape(keyword.lowercase(Locale.ROOT))}%"
                predicates +=
                    cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, ESCAPE),
                        cb.like(cb.lower(root.get("contentMarkdown")), pattern, ESCAPE),
                    )
            }
            cb.and(*predicates.toTypedArray())
        }

    private fun escape(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
}
