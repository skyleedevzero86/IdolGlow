package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import com.sleekydz86.idolglow.ops.domain.OpsIncidentStatus
import com.sleekydz86.idolglow.ops.domain.OpsVerifyResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class OpsRecoveryVerifier(
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
    private val opsIncidentPort: OpsIncidentPort,
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
) {
    @Suppress("ReturnCount")
    @Transactional
    fun verify(jobId: Long): OpsVerifyResult? {
        val job = opsRecoveryJobPort.findById(jobId) ?: return null
        val incident = opsIncidentPort.findByIdForUpdate(job.incidentId) ?: return null
        if (incident.status != OpsIncidentStatus.EXECUTING || incident.recoveryJobId != jobId) return null
        val targets = opsRecoveryJobPort.findItems(jobId).map { it.deadLetterId }
        val remaining = targets.filter { archiveDeadLetterPort.findById(it)?.isReprocessed() != true }
        val result = if (remaining.isEmpty()) OpsVerifyResult.VERIFIED else OpsVerifyResult.VERIFY_FAILED
        val now = LocalDateTime.now()
        incident.finishVerification(result, now)
        opsIncidentPort.save(incident)
        val detail = "job=$jobId outcome=${job.outcome} remaining=${remaining.joinToString(",")}"
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incident.id, result.name, detail, now))
        return result
    }
}
