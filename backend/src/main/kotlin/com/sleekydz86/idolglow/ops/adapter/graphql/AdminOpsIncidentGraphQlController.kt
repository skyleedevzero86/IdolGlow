package com.sleekydz86.idolglow.ops.adapter.graphql

import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentDetailView
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentQueryService
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentSummaryView
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasAnyRole('OPERATOR','APPROVER','ADMIN')")
class AdminOpsIncidentGraphQlController(
    private val queryService: OpsIncidentQueryService,
) {
    @QueryMapping
    fun opsIncidents(): List<OpsIncidentSummaryView> = queryService.list()

    @QueryMapping
    fun opsIncident(
        @Argument id: Long,
    ): OpsIncidentDetailView = queryService.detail(id)
}
