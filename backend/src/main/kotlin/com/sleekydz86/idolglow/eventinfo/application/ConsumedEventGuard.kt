package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.ConsumedEventPort
import com.sleekydz86.idolglow.eventinfo.domain.ConsumedEvent
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamMetrics
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.LocalDateTime

@Component
class ConsumedEventGuard(
    private val consumedEventPort: ConsumedEventPort,
    private val streamMetrics: StreamMetrics,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun firstDelivery(
        consumerName: String,
        eventId: String,
    ): ConsumedEvent? {
        val duplicate = consumedEventPort.exists(consumerName, eventId)
        countAfterCommit(consumerName, duplicate)
        if (duplicate) return null
        return consumedEventPort.save(
            ConsumedEvent(consumerName = consumerName, eventId = eventId, processedAt = LocalDateTime.now()),
        )
    }

    private fun countAfterCommit(
        consumerName: String,
        duplicate: Boolean,
    ) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            streamMetrics.consumed(consumerName, duplicate)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() {
                    streamMetrics.consumed(consumerName, duplicate)
                }
            },
        )
    }
}
