package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveOutboxPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveOutbox
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArticleChangedEvent
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleSnapshot
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import java.time.OffsetDateTime
import java.util.UUID

@Component
@Transactional(propagation = Propagation.MANDATORY)
class ArchiveOutboxRecorder(
    private val archiveOutboxPort: ArchiveOutboxPort,
    private val objectMapper: ObjectMapper,
) {
    @EventListener
    fun onArticleChanged(event: IdolGlowArticleChangedEvent) {
        val group = event.snapshot.group
        val changeType =
            when {
                group == null -> ArchiveChangeType.DELETED
                event.wasArchived -> ArchiveChangeType.UPDATED
                else -> ArchiveChangeType.CREATED
            }
        recordArticle(event, changeType)
    }

    fun recordSchool(
        schoolId: Long,
        changeType: ArchiveChangeType,
        version: Long,
        snapshot: ArchiveChangeSnapshot?,
    ): ArchiveOutbox = save(ArchiveTargetType.SCHOOL, schoolId, changeType, version, snapshot)

    fun recordGuidePlace(
        placeId: Long,
        changeType: ArchiveChangeType,
        version: Long,
        snapshot: ArchiveChangeSnapshot?,
    ): ArchiveOutbox = save(ArchiveTargetType.GUIDE_PLACE, placeId, changeType, version, snapshot)

    private fun recordArticle(
        event: IdolGlowArticleChangedEvent,
        changeType: ArchiveChangeType,
    ): ArchiveOutbox =
        save(ArchiveTargetType.ARTICLE, event.articleId, changeType, event.version, event.snapshot.toChangeSnapshot())

    private fun save(
        targetType: ArchiveTargetType,
        targetId: Long,
        changeType: ArchiveChangeType,
        version: Long,
        snapshot: ArchiveChangeSnapshot?,
    ): ArchiveOutbox {
        val message =
            ArchiveChangeMessage(
                eventId = UUID.randomUUID().toString(),
                changeType = changeType.name,
                targetType = targetType.name,
                targetId = targetId,
                version = version,
                occurredAt = OffsetDateTime.now().toString(),
                snapshot = snapshot.takeIf { changeType != ArchiveChangeType.DELETED },
            )
        return archiveOutboxPort.save(
            ArchiveOutbox(
                eventId = message.eventId,
                targetType = targetType,
                targetId = targetId,
                changeType = changeType,
                version = version,
                payload = objectMapper.writeValueAsString(message),
                schemaVersion = message.schemaVersion,
            ),
        )
    }
}

internal fun ArchiveArticleSnapshot.toChangeSnapshot(): ArchiveChangeSnapshot? {
    val archivedGroup = group ?: return null
    return ArchiveChangeSnapshot(
        title = title,
        summary = summary,
        tags = tags,
        group = archivedGroup.code,
        subMenu = subMenu?.code,
        membersOnly = membersOnly,
    )
}
