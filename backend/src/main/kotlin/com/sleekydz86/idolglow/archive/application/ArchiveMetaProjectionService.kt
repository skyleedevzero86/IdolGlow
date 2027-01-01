package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveMetaProjectionPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.eventinfo.application.ConsumedEventGuard
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class ArchiveMetaProjectionService(
    private val consumedEventGuard: ConsumedEventGuard,
    private val archiveMetaProjectionPort: ArchiveMetaProjectionPort,
    private val archivePlaceProjectionWriter: ArchivePlaceProjectionWriter,
) : ArchiveChangeHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    override val consumerName: String = CONSUMER

    @Transactional(isolation = Isolation.READ_COMMITTED)
    override fun handle(message: ArchiveChangeMessage): EventMetaApplyResult {
        require(message.eventId.isNotBlank()) { "아카이브 변경에 변경 ID 가 없습니다. target=${message.messageKey()}" }
        val consumed =
            consumedEventGuard.firstDelivery(CONSUMER, message.eventId) ?: return EventMetaApplyResult.DUPLICATE
        val result = project(message)
        consumed.markResult(result)
        return result
    }

    @Transactional
    fun purgeDeletedBefore(threshold: LocalDateTime): Int = archiveMetaProjectionPort.deleteDeletedBefore(threshold)

    private fun project(message: ArchiveChangeMessage): EventMetaApplyResult {
        val targetType = ArchiveTargetType.valueOf(message.targetType)
        val changeType = ArchiveChangeType.valueOf(message.changeType)
        if (targetType == ArchiveTargetType.GUIDE_PLACE) archivePlaceProjectionWriter.lockOriginal(message.targetId)
        val current = archiveMetaProjectionPort.findForUpdate(targetType, message.targetId)
        if (current != null && current.isNewerThanOrSame(message.version)) {
            logStale(current, message)
            return EventMetaApplyResult.STALE
        }
        if (targetType == ArchiveTargetType.GUIDE_PLACE) {
            projectPlace(changeType, message)
        } else if (changeType == ArchiveChangeType.DELETED) {
            delete(current, targetType, message)
        } else {
            upsert(current, targetType, message)
        }
        return EventMetaApplyResult.APPLIED
    }

    private fun projectPlace(
        changeType: ArchiveChangeType,
        message: ArchiveChangeMessage,
    ) {
        require(changeType == ArchiveChangeType.DELETED || message.snapshot != null) {
            "아카이브 변경에 내용이 없습니다. eventId=${message.eventId}"
        }
        archivePlaceProjectionWriter.syncFromOriginal(message.targetId, message.version)
    }

    private fun delete(
        current: ArchiveMetaProjection?,
        targetType: ArchiveTargetType,
        message: ArchiveChangeMessage,
    ) {
        if (current != null) {
            current.markDeleted(message.version)
            return
        }
        archiveMetaProjectionPort.save(
            ArchiveMetaProjection.deletedMark(targetType, message.targetId, message.version),
        )
    }

    private fun upsert(
        current: ArchiveMetaProjection?,
        targetType: ArchiveTargetType,
        message: ArchiveChangeMessage,
    ) {
        val snapshot = requireNotNull(message.snapshot) { "아카이브 변경에 내용이 없습니다. eventId=${message.eventId}" }
        if (current != null) {
            current.apply(message.version, snapshot)
            return
        }
        archiveMetaProjectionPort.save(
            ArchiveMetaProjection.from(targetType, message.targetId, message.version, snapshot),
        )
    }

    private fun logStale(
        current: ArchiveMetaProjection,
        message: ArchiveChangeMessage,
    ) {
        log.info(
            "이미 같거나 더 새 버전이 반영돼 아카이브 변경을 넘깁니다. target={} applied={} received={}",
            message.messageKey(),
            current.version,
            message.version,
        )
    }

    companion object {
        const val CONSUMER: String = "archive-meta-projection"
    }
}
