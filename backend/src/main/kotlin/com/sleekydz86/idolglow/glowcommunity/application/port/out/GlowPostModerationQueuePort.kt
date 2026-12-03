package com.sleekydz86.idolglow.glowcommunity.application.port.out

import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost

interface GlowPostModerationQueuePort {
    fun findModerationQueue(limit: Int): List<GlowCommunityPost>
}
