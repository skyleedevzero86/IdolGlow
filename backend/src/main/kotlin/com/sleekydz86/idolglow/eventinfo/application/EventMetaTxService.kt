package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventCollectLogPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSourceRefPort
import com.sleekydz86.idolglow.eventinfo.domain.CollectedPerformance
import com.sleekydz86.idolglow.eventinfo.domain.EventCollectLog
import com.sleekydz86.idolglow.eventinfo.domain.EventCollectStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchDecision
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaChangeType
import com.sleekydz86.idolglow.eventinfo.domain.EventPerformanceHasher
import com.sleekydz86.idolglow.eventinfo.domain.EventPerformanceMatcher
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef
import com.sleekydz86.idolglow.eventinfo.domain.EventTitleNormalizer
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class EventMetaTxService(
    private val eventMasterPort: EventMasterPort,
    private val eventSourceRefPort: EventSourceRefPort,
    private val eventCollectLogPort: EventCollectLogPort,
    private val eventMetaOutboxRecorder: EventMetaOutboxRecorder,
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun upsert(item: CollectedPerformance) {
        val normalizedTitle = EventTitleNormalizer.normalize(item.title)
        require(normalizedTitle.isNotEmpty()) { "공연 제목을 정규화하면 비어 있습니다. title=${item.title}" }
        val hash = EventPerformanceHasher.hash(item)
        val existing = eventSourceRefPort.findBySourceAndSourceId(item.source, item.sourceId)
        if (existing != null && existing.matchStatus == EventMatchStatus.CONFIRMED && existing.rawHash == hash) {
            return
        }
        val ref = existing ?: EventSourceRef.create(item.source, item.sourceId)
        val resolved = keepShared(item, ref) ?: matchAgain(item, ref, normalizedTitle)
        ref.record(resolved.globalId, resolved.status, resolved.score, item, hash, LocalDateTime.now())
        eventSourceRefPort.save(ref)
    }

    private fun keepShared(
        item: CollectedPerformance,
        ref: EventSourceRef,
    ): ResolvedMatch? {
        val globalId = ref.confirmedGlobalId()?.takeIf { EventPerformanceMatcher.continues(ref, item) }
        val others = globalId?.let { confirmedOthers(it, ref) }.orEmpty()
        if (globalId == null || others.isEmpty()) return null
        eventMasterPort.findByGlobalId(globalId)?.let { recordUpdate(it, it.refreshLinked(ref, item, others)) }
        return confirmed(globalId)
    }

    private fun confirmedOthers(
        globalId: String,
        ref: EventSourceRef,
    ): List<EventSourceRef> =
        eventSourceRefPort.findByGlobalId(globalId).filter { it.id != ref.id && it.confirmedGlobalId() != null }

    private fun matchAgain(
        item: CollectedPerformance,
        ref: EventSourceRef,
        normalizedTitle: String,
    ): ResolvedMatch {
        val owned = soleConfirmedGlobalId(ref)
        val others = eventMasterPort.findActiveByNormalizedTitle(normalizedTitle).filterNot { it.globalId == owned }
        val decision = EventPerformanceMatcher.decide(item, others)
        return resolve(item, owned, decision)
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun recordRun(
        source: String,
        status: EventCollectStatus,
        itemCount: Int,
        errorMessage: String?,
    ) {
        eventCollectLogPort.save(
            EventCollectLog.record(
                source = source,
                status = status,
                itemCount = itemCount,
                errorMessage = errorMessage,
                collectedAt = LocalDateTime.now(),
            ),
        )
    }

    private fun resolve(
        item: CollectedPerformance,
        owned: String?,
        decision: EventMatchDecision,
    ): ResolvedMatch =
        when {
            decision is EventMatchDecision.Attach -> ResolvedMatch(decision.globalId, decision.status, decision.score)
            owned != null -> keepOwned(item, owned)
            decision is EventMatchDecision.Hold -> ResolvedMatch(null, decision.status, decision.score)
            else -> confirmed(openMaster(item).globalId)
        }

    private fun openMaster(item: CollectedPerformance): EventMaster {
        val master = eventMasterPort.save(EventMaster.open(item))
        eventMetaOutboxRecorder.record(master, EventMetaChangeType.CREATED, emptySet())
        return master
    }

    private fun keepOwned(
        item: CollectedPerformance,
        owned: String,
    ): ResolvedMatch {
        eventMasterPort.findByGlobalId(owned)?.let { recordUpdate(it, it.refresh(item)) }
        return confirmed(owned)
    }

    private fun recordUpdate(
        master: EventMaster,
        changed: Set<String>,
    ) {
        if (changed.isNotEmpty()) eventMetaOutboxRecorder.record(master, EventMetaChangeType.UPDATED, changed)
    }

    private fun confirmed(globalId: String): ResolvedMatch =
        ResolvedMatch(globalId, EventMatchStatus.CONFIRMED, EventPerformanceMatcher.CONFIRMED_SCORE)

    private fun soleConfirmedGlobalId(ref: EventSourceRef): String? {
        val globalId = ref.confirmedGlobalId()
        val sole = globalId != null && eventSourceRefPort.countByGlobalId(globalId) == 1L
        return if (sole) globalId else null
    }

    private data class ResolvedMatch(
        val globalId: String?,
        val status: EventMatchStatus,
        val score: Int,
    )
}
