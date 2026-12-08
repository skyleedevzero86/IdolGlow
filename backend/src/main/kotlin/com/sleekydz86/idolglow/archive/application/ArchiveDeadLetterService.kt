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
import org.springframework.transaction.TransactionException
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class ArchiveDeadLetterService(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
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

    fun reprocess(id: Long): ArchiveDeadLetterReprocessed =
        try {
            val external = archiveDeadLetterTxService.findPendingExternalChange(id)
            if (external == null) {
                archiveDeadLetterTxService.reprocess(id)
            } else {
                archiveDeadLetterTxService.complete(id, archiveDeadLetterTxService.handle(external))
            }
        } catch (e: DataAccessException) {
            throw reprocessFailed(id, e)
        } catch (e: TransactionException) {
            throw reprocessFailed(id, e)
        }

    private fun reprocessFailed(
        id: Long,
        cause: RuntimeException,
    ): CustomException {
        log.warn("실패한 아카이브 변경을 다시 처리하는 트랜잭션이 실패했습니다. id={}", id, cause)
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
