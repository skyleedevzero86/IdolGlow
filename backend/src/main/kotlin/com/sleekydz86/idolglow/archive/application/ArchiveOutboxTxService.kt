package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveOutboxPort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class ArchiveOutboxTxService(
    private val archiveOutboxPort: ArchiveOutboxPort,
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun markSent(outboxId: Long) {
        archiveOutboxPort.findById(outboxId)?.markSent(LocalDateTime.now())
    }
}
