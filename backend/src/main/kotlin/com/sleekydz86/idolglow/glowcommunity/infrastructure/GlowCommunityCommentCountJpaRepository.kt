package com.sleekydz86.idolglow.glowcommunity.infrastructure

import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository

interface GlowCommunityCommentCountJpaRepository : Repository<GlowCommunityPost, Long> {
    @Query(
        value =
            "SELECT DISTINCT c.target_key FROM content_comments c " +
                "WHERE c.user_id = :userId AND c.target_type = 'GLOW_COMMUNITY_POST'",
        nativeQuery = true,
    )
    fun findCommentedPostKeys(userId: Long): List<String>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p.id from GlowCommunityPost p where p.id in :postIds order by p.id asc")
    fun lockIdsIn(postIds: Collection<Long>): List<Long>

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        value =
            "UPDATE glow_community_posts SET " +
                "comment_count = (SELECT COUNT(*) FROM content_comments c " +
                "WHERE c.target_type = 'GLOW_COMMUNITY_POST' " +
                "AND c.target_key = CONCAT(glow_community_posts.id, '') AND c.deleted_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM users u " +
                "WHERE u.id = c.user_id AND u.account_status = 'WITHDRAWN')) " +
                "WHERE id IN (:postIds)",
        nativeQuery = true,
    )
    fun recountCommentCounts(postIds: Collection<Long>): Int
}
