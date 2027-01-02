package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetter
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetterChange
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class ArchiveDeadLetterTxService(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
    private val archiveChangeHandlers: List<ArchiveChangeHandler>,
    private val adminAuditService: AdminAuditService,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun reprocess(id: Long): ArchiveDeadLetterReprocessed {
        val deadLetter = lockPending(id)
        val result = handle(changeOf(deadLetter))
        deadLetter.markReprocessed(LocalDateTime.now())
        adminAuditService.log(AUDIT_ACTION, AUDIT_TARGET, deadLetter.id, "result=$result")
        return ArchiveDeadLetterReprocessed(ArchiveDeadLetterView.from(deadLetter), result)
    }

    @Transactional(readOnly = true)
    fun findPendingExternalChange(id: Long): ArchiveDeadLetterChange? {
        val change = archiveDeadLetterPort.findChange(id)?.takeIf { it.reprocessedAt == null } ?: return null
        val handler = archiveChangeHandlers.firstOrNull { it.consumerName == change.consumerName }
        return change.takeIf { handler?.callsExternalSystem == true }
    }

    fun handle(change: ArchiveDeadLetterChange): EventMetaApplyResult = runHandler(change, handlerOf(change))

    @Transactional
    fun complete(
        id: Long,
        result: EventMetaApplyResult,
    ): ArchiveDeadLetterReprocessed {
        val deadLetter = lockPending(id)
        deadLetter.markReprocessed(LocalDateTime.now())
        adminAuditService.log(AUDIT_ACTION, AUDIT_TARGET, deadLetter.id, "result=$result")
        return ArchiveDeadLetterReprocessed(ArchiveDeadLetterView.from(deadLetter), result)
    }

    private fun lockPending(id: Long): ArchiveDeadLetter {
        val deadLetter =
            archiveDeadLetterPort.findByIdForUpdate(id)
                ?: throw CustomException(ArchiveExceptionType.DEAD_LETTER_NOT_FOUND)
        if (deadLetter.isReprocessed()) throw CustomException(ArchiveExceptionType.DEAD_LETTER_ALREADY_REPROCESSED)
        return deadLetter
    }

    private fun changeOf(deadLetter: ArchiveDeadLetter): ArchiveDeadLetterChange =
        ArchiveDeadLetterChange(
            id = deadLetter.id,
            consumerName = deadLetter.consumerName,
            eventId = deadLetter.eventId,
            payload = deadLetter.payload,
            reprocessedAt = deadLetter.reprocessedAt,
        )

    private fun handlerOf(deadLetter: ArchiveDeadLetterChange): ArchiveChangeHandler =
        archiveChangeHandlers.firstOrNull { it.consumerName == deadLetter.consumerName }
            ?: throw CustomException(ArchiveExceptionType.DEAD_LETTER_UNKNOWN_CONSUMER)

    private fun runHandler(
        deadLetter: ArchiveDeadLetterChange,
        handler: ArchiveChangeHandler,
    ): EventMetaApplyResult =
        try {
            handler.handle(objectMapper.readValue(deadLetter.payload, ArchiveChangeMessage::class.java))
        } catch (e: DataAccessException) {
            throw reprocessFailed(deadLetter, e)
        } catch (e: JacksonException) {
            throw reprocessFailed(deadLetter, e)
        } catch (e: IllegalArgumentException) {
            throw reprocessFailed(deadLetter, e)
        } catch (e: IllegalStateException) {
            throw reprocessFailed(deadLetter, e)
        }

    private fun reprocessFailed(
        deadLetter: ArchiveDeadLetterChange,
        cause: RuntimeException,
    ): CustomException {
        log.warn(
            "실패한 아카이브 변경을 다시 처리하지 못했습니다. id={} consumer={} eventId={}",
            deadLetter.id,
            deadLetter.consumerName,
            deadLetter.eventId,
            cause,
        )
        return CustomException(ArchiveExceptionType.DEAD_LETTER_REPROCESS_FAILED)
    }

    companion object {
        private const val AUDIT_ACTION = "ARCHIVE_DEAD_LETTER_REPROCESS"
        private const val AUDIT_TARGET = "ARCHIVE_DEAD_LETTER"
    }
}
