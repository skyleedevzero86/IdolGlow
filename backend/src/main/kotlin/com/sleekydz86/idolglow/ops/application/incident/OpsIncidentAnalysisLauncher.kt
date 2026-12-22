package com.sleekydz86.idolglow.ops.application.incident

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Lazy
import org.springframework.dao.DataAccessException
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component

@Component
class OpsIncidentAnalysisLauncher(
    @Lazy private val proposalService: OpsIncidentProposalService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Async("opsIncidentExecutor")
    fun launch(incidentId: Long) {
        analyzeNow(incidentId)
    }

    fun analyzeNow(incidentId: Long) {
        try {
            proposalService.analyze(incidentId)
        } catch (e: DataAccessException) {
            log.warn("장애 분석 저장 실패 incidentId={}", incidentId, e)
        } catch (e: IllegalStateException) {
            log.warn("장애 분석 상태 충돌 incidentId={}", incidentId, e)
        } catch (e: IllegalArgumentException) {
            log.warn("장애 복구 제안 저장 거절 incidentId={}", incidentId, e)
        }
    }
}
