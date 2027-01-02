package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.application.EventSearchReconcileResult
import com.sleekydz86.idolglow.eventinfo.application.EventSearchReconcileService
import com.sleekydz86.idolglow.eventinfo.application.EventSearchRepairResult
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminEventSearchGraphQlController(
    private val eventSearchReconcileService: EventSearchReconcileService,
) {
    @QueryMapping
    fun adminEventSearchReconcile(): EventSearchReconcileResult = eventSearchReconcileService.reconcile()

    @MutationMapping
    fun repairEventSearch(): EventSearchRepairResult = eventSearchReconcileService.repair()
}
