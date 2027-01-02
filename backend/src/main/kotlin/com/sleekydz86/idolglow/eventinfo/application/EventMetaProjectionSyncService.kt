package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaProjectionPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaProjection
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.resilience.annotation.Retryable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional

@Service
class EventMetaProjectionSyncService(
    private val eventMasterPort: EventMasterPort,
    private val eventMetaProjectionPort: EventMetaProjectionPort,
) {
    @Retryable(
        includes = [ConcurrencyFailureException::class, DataIntegrityViolationException::class],
        maxRetries = 3,
        delay = RETRY_DELAY_MS,
        jitter = RETRY_DELAY_MS,
        multiplier = 2.0,
    )
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun syncFromOriginal(globalId: String): Boolean {
        val current = eventMetaProjectionPort.findForUpdate(globalId)
        val master = eventMasterPort.findByGlobalId(globalId)
        if (master == null || (current != null && !needsSync(current, master))) return false
        write(current, master)
        return true
    }

    private fun needsSync(
        current: EventMetaProjection,
        master: EventMaster,
    ): Boolean =
        current.metaVersion < master.metaVersion ||
            (current.metaVersion == master.metaVersion && current.snapshot() != master.snapshot())

    private fun write(
        current: EventMetaProjection?,
        master: EventMaster,
    ) {
        if (current != null) return current.apply(master.metaVersion, master.snapshot())
        eventMetaProjectionPort.insert(
            EventMetaProjection.from(master.globalId, master.metaVersion, master.snapshot()),
        )
    }

    companion object {
        private const val RETRY_DELAY_MS: Long = 20
    }
}
