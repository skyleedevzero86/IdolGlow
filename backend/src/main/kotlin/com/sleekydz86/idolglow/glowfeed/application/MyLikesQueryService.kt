package com.sleekydz86.idolglow.glowfeed.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.application.dto.MyLikedItemResult
import com.sleekydz86.idolglow.glowfeed.application.port.`in`.MyLikesQueryUseCase
import com.sleekydz86.idolglow.glowfeed.application.port.out.GlowFeedContentPort
import com.sleekydz86.idolglow.glowfeed.application.port.out.GlowFeedIndexPort
import com.sleekydz86.idolglow.glowfeed.domain.GlowFeedKind
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class MyLikesQueryService(
    private val glowFeedIndexPort: GlowFeedIndexPort,
    contentPorts: List<GlowFeedContentPort>,
) : MyLikesQueryUseCase {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    private val contentPorts: Map<GlowFeedKind, GlowFeedContentPort> = contentPorts.associateBy { it.kind }

    override fun findMyLikes(userId: Long): List<MyLikedItemResult> {
        val entries = glowFeedIndexPort.findLikedBy(userId, LocalDate.now(clock), MAX_ITEMS)
        val contents =
            entries
                .groupBy { it.kind }
                .mapValues { (kind, grouped) -> contentPorts[kind]?.load(grouped.map { it.refId }).orEmpty() }
        return entries.mapNotNull { entry ->
            val content = contents[entry.kind]?.get(entry.refId) ?: return@mapNotNull null
            MyLikedItemResult(
                targetType = entry.kind.likeTargetType.name,
                targetKey = entry.likeKey,
                title = content.title,
                path = content.path,
                imageUrl = content.imageUrl,
            )
        }
    }

    private companion object {
        const val MAX_ITEMS = 100
    }
}
