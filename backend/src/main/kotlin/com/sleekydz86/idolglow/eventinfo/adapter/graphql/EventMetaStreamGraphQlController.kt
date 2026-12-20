package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.application.EventMetaDeadLetterService
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklog
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class EventMetaStreamGraphQlController(
    private val eventMetaDeadLetterService: EventMetaDeadLetterService,
) {
    @QueryMapping
    fun adminEventMetaStreamBacklog(): StreamBacklog = eventMetaDeadLetterService.backlog()
}
