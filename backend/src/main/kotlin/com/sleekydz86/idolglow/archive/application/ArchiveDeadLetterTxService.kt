package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class ArchiveDeadLetterTxService(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
) {
    @Transactional
    fun markReprocessed(id: Long): ArchiveDeadLetterView {
        val deadLetter =
            archiveDeadLetterPort.findById(id)
                ?: throw CustomException(ArchiveExceptionType.DEAD_LETTER_NOT_FOUND)
        if (!deadLetter.isReprocessed()) deadLetter.markReprocessed(LocalDateTime.now())
        return ArchiveDeadLetterView.from(deadLetter)
    }
}
