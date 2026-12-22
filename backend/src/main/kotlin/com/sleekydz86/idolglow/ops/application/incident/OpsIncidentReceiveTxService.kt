package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsIncidentEvent
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class OpsIncidentReceiveTxService(
    private val opsIncidentPort: OpsIncidentPort,
) {
    @Transactional
    fun touch(
        alert: GrafanaAlert,
        now: LocalDateTime,
    ): OpsIncident? {
        val foundId = opsIncidentPort.findIdByAlert(requireNotNull(alert.ruleUid), alert.fingerprint, alert.startsAt)
        val incident = foundId?.let(opsIncidentPort::findByIdForUpdate) ?: return null
        incident.receivedAgain(now)
        return opsIncidentPort.save(incident)
    }

    @Transactional
    fun create(
        alert: GrafanaAlert,
        now: LocalDateTime,
    ): OpsIncident {
        val saved =
            opsIncidentPort.save(
                OpsIncident(
                    ruleUid = requireNotNull(alert.ruleUid),
                    fingerprint = alert.fingerprint,
                    startsAt = alert.startsAt,
                    alertName = alert.alertName,
                    lastReceivedAt = now,
                ),
            )
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(saved.id, "RECEIVED", "rule=${saved.ruleUid}", now))
        return saved
    }

    @Transactional
    fun markResolved(alert: GrafanaAlert) {
        val foundId =
            opsIncidentPort.findIdByAlert(requireNotNull(alert.ruleUid), alert.fingerprint, alert.startsAt) ?: return
        val incident = opsIncidentPort.findByIdForUpdate(foundId) ?: return
        val at = alert.endsAt ?: LocalDateTime.now()
        incident.markAlertResolved(at)
        opsIncidentPort.save(incident)
        opsIncidentPort.saveEvent(OpsIncidentEvent.system(incident.id, "ALERT_RESOLVED", null, at))
    }
}
