package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.event.ContentCommentCreatedEvent
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class ContentCommentNotificationListener(
    private val contentCommentNotificationTxService: ContentCommentNotificationTxService,
    meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val succeeded = meterRegistry.counter(METRIC, "result", "success")
    private val failed = meterRegistry.counter(METRIC, "result", "failure")

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    fun handle(event: ContentCommentCreatedEvent) {
        runCatching { contentCommentNotificationTxService.notify(event) }
            .onSuccess { succeeded.increment() }
            .onFailure {
                failed.increment()
                log.warn("댓글 알림 생성 실패 commentId={} error={}", event.commentId, it.message)
            }
    }

    companion object {
        const val METRIC = "idolglow.comment.notification"
    }
}
