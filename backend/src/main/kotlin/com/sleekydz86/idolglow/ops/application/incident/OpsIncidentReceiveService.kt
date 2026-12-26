package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.domain.OpsIncident
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class OpsIncidentReceiveService(
    private val parser: GrafanaAlertParser,
    private val txService: OpsIncidentReceiveTxService,
    private val analysisLauncher: OpsIncidentAnalysisLauncher,
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun receive(body: ByteArray): GrafanaAlertReceipt {
        val alerts = parser.parse(body)
        val accepted = alerts.filter(OpsAlertPolicy::accepts)
        val failed = accepted.count { !handled(it) }
        return GrafanaAlertReceipt(accepted.size - failed, alerts.size - accepted.size, failed)
    }

    private fun handled(alert: GrafanaAlert): Boolean =
        try {
            if (alert.firing) receiveFiring(alert) else txService.markResolved(alert)
            true
        } catch (e: DataAccessException) {
            log.warn("경보 처리 실패 rule={} fingerprint={}", alert.ruleUid, alert.fingerprint, e)
            false
        }

    private fun receiveFiring(alert: GrafanaAlert) {
        val now = LocalDateTime.now()
        val touched = txService.touch(alert, now)
        if (touched == null) {
            createOrMerge(alert, now)?.let { analysisLauncher.launch(it.id) }
            return
        }
        if (touched.analyzedAt != null && touched.canAnalyze(opsRecoveryJobPort.dbNow())) {
            analysisLauncher.launch(touched.id)
        }
    }

    private fun createOrMerge(
        alert: GrafanaAlert,
        now: LocalDateTime,
    ): OpsIncident? =
        try {
            txService.create(alert, now)
        } catch (e: DataIntegrityViolationException) {
            log.info(
                "같은 경보가 동시에 들어와 기존 장애 기록에 합칩니다. fingerprint={} cause={}",
                alert.fingerprint,
                e.javaClass.simpleName,
            )
            requireNotNull(txService.touch(alert, now)) { "합칠 장애 기록이 없습니다. fingerprint=${alert.fingerprint}" }
            null
        }
}
