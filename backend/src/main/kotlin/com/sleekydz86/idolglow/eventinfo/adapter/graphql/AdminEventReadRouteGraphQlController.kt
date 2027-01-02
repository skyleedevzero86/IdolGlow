package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.application.EventMetaBackfillResult
import com.sleekydz86.idolglow.eventinfo.application.EventMetaReconciliationView
import com.sleekydz86.idolglow.eventinfo.application.EventReadRouteView
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchResult
import com.sleekydz86.idolglow.eventinfo.application.EventReadSwitchService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminEventReadRouteGraphQlController(
    private val eventReadSwitchService: EventReadSwitchService,
) {
    @QueryMapping
    fun adminEventReadRoute(): EventReadRouteView = eventReadSwitchService.route()

    @QueryMapping
    fun adminEventMetaReconciliation(): EventMetaReconciliationView = eventReadSwitchService.reconcile()

    @MutationMapping
    fun backfillEventMetaProjection(): EventMetaBackfillResult = eventReadSwitchService.backfill()

    @MutationMapping
    fun changeEventReadRoute(
        @Argument source: String,
        @Argument reason: String,
    ): EventReadSwitchResult = eventReadSwitchService.change(source, reason)
}
