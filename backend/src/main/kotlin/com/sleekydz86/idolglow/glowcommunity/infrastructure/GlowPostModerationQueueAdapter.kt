package com.sleekydz86.idolglow.glowcommunity.infrastructure

import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowPostModerationQueuePort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component

@Component
class GlowPostModerationQueueAdapter(
    private val glowCommunityPostJpaRepository: GlowCommunityPostJpaRepository,
) : GlowPostModerationQueuePort {
    override fun findModerationQueue(limit: Int): List<GlowCommunityPost> =
        glowCommunityPostJpaRepository.findModerationQueue(
            GlowCommunityPost.AUTO_BLIND_REASON,
            PageRequest.of(0, limit),
        )
}
