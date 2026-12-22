package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentAnalysisLauncher
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.scheduling.annotation.Async
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class OpsRecoveryRunner(
    private val executor: OpsRecoveryExecutor,
    private val reopener: OpsIncidentReopener,
    private val opsIncidentPort: OpsIncidentPort,
    private val analysisLauncher: OpsIncidentAnalysisLauncher,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = TICK_MILLIS, initialDelay = TICK_MILLIS)
    @SchedulerLock(name = "opsRecoveryRunner", lockAtMostFor = "PT1M", lockAtLeastFor = "PT5S")
    fun tick() {
        guarded("tick") {
            reopener.reopenRejected()
            opsIncidentPort.findUnanalyzedOpenIds().forEach(analysisLauncher::analyzeNow)
            executor.drain()
        }
    }

    @Async("opsIncidentExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onQueued(event: OpsRecoveryQueued) {
        guarded("job=${event.jobId}") { executor.drain() }
    }

    private fun guarded(
        label: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (e: DataAccessException) {
            log.warn("복구 실행기 DB 오류 {}", label, e)
        }
    }

    companion object {
        const val TICK_MILLIS: Long = 10_000
    }
}
