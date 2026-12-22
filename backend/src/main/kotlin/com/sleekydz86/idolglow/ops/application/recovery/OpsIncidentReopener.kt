package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsIncidentStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class OpsIncidentReopener(
    private val opsIncidentPort: OpsIncidentPort,
) {
    @Transactional
    fun reopenRejected(): Int = opsIncidentPort.findProposedWithRejectedRequestIds().count(::reopen)

    private fun reopen(incidentId: Long): Boolean {
        val incident =
            opsIncidentPort
                .findByIdForUpdate(incidentId)
                ?.takeIf { it.status == OpsIncidentStatus.PROPOSED }
                ?: return false
        incident.reopen()
        opsIncidentPort.save(incident)
        val detail = "request=${incident.changeRequestId} rejected"
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incident.id, "REOPENED", detail, LocalDateTime.now()))
        return true
    }
}
