package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetter
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class ArchiveDeadLetterService(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
    private val archiveChangeHandlers: List<ArchiveChangeHandler>,
    private val archiveDeadLetterTxService: ArchiveDeadLetterTxService,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun record(failed: FailedArchiveChange): Boolean {
        val eventId = readEventId(failed.payload) ?: failed.fallbackEventId
        if (archiveDeadLetterPort.exists(failed.consumerName, eventId)) return false
        archiveDeadLetterPort.save(
            ArchiveDeadLetter(
                consumerName = failed.consumerName,
                eventId = eventId,
                payload = failed.payload,
                errorType = failed.errorType,
                failedAt = LocalDateTime.now(),
            ),
        )
        log.warn(
            "아카이브 변경 처리가 계속 실패해 실패 목록에 남깁니다. consumer={} eventId={} error={}",
            failed.consumerName,
            eventId,
            failed.errorType,
        )
        return true
    }

    @Transactional(readOnly = true)
    fun list(pendingOnly: Boolean): List<ArchiveDeadLetterView> =
        archiveDeadLetterPort.findRecent(pendingOnly).map(ArchiveDeadLetterView::from)

    fun reprocess(id: Long): ArchiveDeadLetterReprocessed {
        val deadLetter = pending(id)
        val handler =
            archiveChangeHandlers.firstOrNull { it.consumerName == deadLetter.consumerName }
                ?: throw CustomException(ArchiveExceptionType.DEAD_LETTER_UNKNOWN_CONSUMER)
        val result = runHandler(deadLetter, handler)
        return ArchiveDeadLetterReprocessed(archiveDeadLetterTxService.markReprocessed(id), result)
    }

    private fun pending(id: Long): ArchiveDeadLetter {
        val deadLetter =
            archiveDeadLetterPort.findById(id)
                ?: throw CustomException(ArchiveExceptionType.DEAD_LETTER_NOT_FOUND)
        if (deadLetter.isReprocessed()) throw CustomException(ArchiveExceptionType.DEAD_LETTER_ALREADY_REPROCESSED)
        return deadLetter
    }

    private fun runHandler(
        deadLetter: ArchiveDeadLetter,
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
        deadLetter: ArchiveDeadLetter,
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

    private fun readEventId(payload: String): String? =
        try {
            objectMapper.readValue(payload, ArchiveChangeMessage::class.java).eventId.ifBlank { null }
        } catch (e: JacksonException) {
            log.warn("실패한 아카이브 변경에서 변경 ID를 읽지 못했습니다. error={}", e.javaClass.simpleName)
            null
        }

    companion object {
        const val CONSUMER: String = "archive-dead-letter"
    }
}

data class FailedArchiveChange(
    val consumerName: String,
    val payload: String,
    val errorType: String?,
    val fallbackEventId: String,
)

data class ArchiveDeadLetterView(
    val id: Long,
    val consumerName: String,
    val eventId: String,
    val errorType: String?,
    val failedAt: LocalDateTime,
    val reprocessedAt: LocalDateTime?,
) {
    companion object {
        fun from(deadLetter: ArchiveDeadLetter): ArchiveDeadLetterView =
            ArchiveDeadLetterView(
                id = deadLetter.id,
                consumerName = deadLetter.consumerName,
                eventId = deadLetter.eventId,
                errorType = deadLetter.errorType,
                failedAt = deadLetter.failedAt,
                reprocessedAt = deadLetter.reprocessedAt,
            )
    }
}

data class ArchiveDeadLetterReprocessed(
    val deadLetter: ArchiveDeadLetterView,
    val result: EventMetaApplyResult,
)
