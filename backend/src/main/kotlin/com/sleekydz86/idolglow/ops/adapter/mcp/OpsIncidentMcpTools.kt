package com.sleekydz86.idolglow.ops.adapter.mcp

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentQueryService
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentSummaryView
import org.springframework.ai.mcp.annotation.McpTool
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = ["spring.ai.mcp.server.enabled"], havingValue = "true")
class OpsIncidentMcpTools(
    private val queryService: OpsIncidentQueryService,
) {
    @McpTool(
        name = "list_ops_incidents",
        description =
            "운영 장애 기록 최근 50건을 조회한다. 상태, 경보 이름, 복구 제안 요청 상태, 실행 결과, 복구 확인 결과를 준다. " +
                "읽기만 하며 아무것도 바꾸지 않는다.",
    )
    fun listOpsIncidents(): List<OpsIncidentSummaryView> = queryService.list()
}
