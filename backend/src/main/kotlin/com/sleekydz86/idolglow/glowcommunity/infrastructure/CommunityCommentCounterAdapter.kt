package com.sleekydz86.idolglow.glowcommunity.infrastructure

import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import org.springframework.stereotype.Component

@Component
class CommunityCommentCounterAdapter(
    private val commentCountJpaRepository: GlowCommunityCommentCountJpaRepository,
) : CommunityCommentCounter {
    override fun recountCommentsOfAuthor(userId: Long) {
        val postIds = commentCountJpaRepository.findCommentedPostKeys(userId).mapNotNull { it.toLongOrNull() }
        if (postIds.isEmpty()) return
        val locked = commentCountJpaRepository.lockIdsIn(postIds)
        if (locked.isEmpty()) return
        commentCountJpaRepository.recountCommentCounts(locked)
    }
}
