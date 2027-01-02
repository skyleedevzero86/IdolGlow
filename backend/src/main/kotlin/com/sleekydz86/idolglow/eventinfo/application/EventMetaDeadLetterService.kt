package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaDeadLetterPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaDeadLetter
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventMetaDeadLetterExceptionType
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklog
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklogReader
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamKind
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Service
class EventMetaDeadLetterService(
    private val eventMetaDeadLetterPort: EventMetaDeadLetterPort,
    private val eventMetaProjectionService: EventMetaProjectionService,
    private val eventInterestAlertService: EventInterestAlertService,
    private val eventSearchIndexService: EventSearchIndexService,
    private val eventMetaDeadLetterTxService: EventMetaDeadLetterTxService,
    private val objectMapper: ObjectMapper,
    private val streamMetrics: StreamMetrics,
    private val streamBacklogReader: StreamBacklogReader,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun record(failed: FailedEventMetaRecord): Boolean {
        val eventId = readEventId(failed.payload) ?: failed.fallbackEventId
        if (eventMetaDeadLetterPort.exists(failed.consumerName, eventId)) return false
        eventMetaDeadLetterPort.save(
            EventMetaDeadLetter(
                consumerName = failed.consumerName,
                eventId = eventId,
                payload = storable(failed.payload),
                errorType = failed.errorType,
                failedAt = LocalDateTime.now(),
            ),
        )
        log.warn(
            "공연 메타 이벤트 처리가 계속 실패해 실패 목록에 남깁니다. consumer={} eventId={} error={}",
            failed.consumerName,
            eventId,
            failed.errorType,
        )
        return true
    }

    @Transactional(readOnly = true)
    fun list(pendingOnly: Boolean): List<EventMetaDeadLetterView> =
        eventMetaDeadLetterPort.findRecent(pendingOnly).map(EventMetaDeadLetterView::from)

    @Transactional(readOnly = true)
    fun backlog(): StreamBacklog = streamBacklogReader.backlog(StreamKind.EVENT)

    fun reprocess(id: Long): EventMetaDeadLetterReprocessed {
        val deadLetter = pending(id)
        val handler =
            handlerFor(deadLetter.consumerName)
                ?: throw CustomException(EventMetaDeadLetterExceptionType.UNKNOWN_CONSUMER)
        val reprocessed =
            runCatching {
                val result = runHandler(deadLetter, handler)
                EventMetaDeadLetterReprocessed(eventMetaDeadLetterTxService.markReprocessed(id), result)
            }.onFailure { streamMetrics.reprocessed(StreamKind.EVENT, success = false) }
                .getOrThrow()
        streamMetrics.reprocessed(StreamKind.EVENT, success = true)
        return reprocessed
    }

    private fun pending(id: Long): EventMetaDeadLetter {
        val deadLetter =
            eventMetaDeadLetterPort.findById(id)
                ?: throw CustomException(EventMetaDeadLetterExceptionType.NOT_FOUND)
        if (deadLetter.isReprocessed()) throw CustomException(EventMetaDeadLetterExceptionType.ALREADY_REPROCESSED)
        return deadLetter
    }

    private fun runHandler(
        deadLetter: EventMetaDeadLetter,
        handler: (EventMetaMessage) -> EventMetaApplyResult,
    ): EventMetaApplyResult =
        try {
            handler(requireNotNull(messageOf(deadLetter.payload)) { "실패 메시지 내용이 비어 있습니다. id=${deadLetter.id}" })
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
        deadLetter: EventMetaDeadLetter,
        cause: RuntimeException,
    ): CustomException {
        log.warn(
            "실패한 공연 메타 이벤트를 다시 처리하지 못했습니다. id={} consumer={} eventId={}",
            deadLetter.id,
            deadLetter.consumerName,
            deadLetter.eventId,
            cause,
        )
        return CustomException(EventMetaDeadLetterExceptionType.REPROCESS_FAILED)
    }

    private fun handlerFor(consumerName: String): ((EventMetaMessage) -> EventMetaApplyResult)? =
        when (consumerName) {
            EventMetaProjectionService.CONSUMER -> eventMetaProjectionService::apply
            EventInterestAlertService.CONSUMER -> eventInterestAlertService::handle
            EventSearchIndexService.CONSUMER -> eventSearchIndexService::handle
            else -> null
        }

    private fun readEventId(payload: String): String? =
        try {
            messageOf(payload)
                ?.eventId
                ?.takeIf { it.isNotBlank() && it.length <= EVENT_ID_MAX && it.none(Char::isISOControl) }
        } catch (e: JacksonException) {
            log.warn("실패 메시지에서 이벤트 ID를 읽지 못했습니다. error={}", e.javaClass.simpleName)
            null
        }

    private fun messageOf(payload: String): EventMetaMessage? =
        objectMapper.readValue(payload, EventMetaMessage::class.java)

    private fun storable(payload: String): String {
        val text = payload.replace(NUL, "")
        if (text.toByteArray().size <= PAYLOAD_MAX_BYTES) return text
        log.warn("실패 메시지가 저장 한도보다 길어 앞부분만 남깁니다. length={}", text.length)
        return text.take(PAYLOAD_KEPT_CHARS).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
    }

    companion object {
        const val CONSUMER: String = "event-meta-dead-letter"
        private const val NUL: String = "\u0000"
        private const val PAYLOAD_MAX_BYTES: Int = 65_535
        private const val PAYLOAD_KEPT_CHARS: Int = 20_000
        private const val EVENT_ID_MAX: Int = 80
    }
}

data class FailedEventMetaRecord(
    val consumerName: String,
    val payload: String,
    val errorType: String?,
    val fallbackEventId: String,
)

data class EventMetaDeadLetterView(
    val id: Long,
    val consumerName: String,
    val eventId: String,
    val errorType: String?,
    val failedAt: LocalDateTime,
    val reprocessedAt: LocalDateTime?,
) {
    companion object {
        fun from(deadLetter: EventMetaDeadLetter): EventMetaDeadLetterView =
            EventMetaDeadLetterView(
                id = deadLetter.id,
                consumerName = deadLetter.consumerName,
                eventId = deadLetter.eventId,
                errorType = deadLetter.errorType,
                failedAt = deadLetter.failedAt,
                reprocessedAt = deadLetter.reprocessedAt,
            )
    }
}

data class EventMetaDeadLetterReprocessed(
    val deadLetter: EventMetaDeadLetterView,
    val result: EventMetaApplyResult,
)
