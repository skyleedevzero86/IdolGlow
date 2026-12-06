package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.application.EventMatchComparisonView
import com.sleekydz86.idolglow.eventinfo.application.EventMatchConflictPage
import com.sleekydz86.idolglow.eventinfo.application.EventMatchReviewService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminEventMatchGraphQlController(
    private val eventMatchReviewService: EventMatchReviewService,
) {
    @QueryMapping
    fun adminEventMatchConflicts(
        @Argument page: Int?,
    ): EventMatchConflictPage = eventMatchReviewService.listConflictPage(page ?: FIRST_PAGE)

    @QueryMapping
    fun adminEventMatchComparison(
        @Argument left: String,
        @Argument right: String,
    ): EventMatchComparisonView = eventMatchReviewService.compare(left, right)

    companion object {
        private const val FIRST_PAGE = 1
    }
}
