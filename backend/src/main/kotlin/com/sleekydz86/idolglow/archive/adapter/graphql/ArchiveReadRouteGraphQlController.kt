package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchivePlaceBackfillService
import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceBackfillResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReconciliationResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadRouteResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchHistoryResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveReadRouteGraphQlController(
    private val archiveReadSwitchService: ArchiveReadSwitchService,
    private val archivePlaceBackfillService: ArchivePlaceBackfillService,
) {
    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveReadRoutes(): List<ArchiveReadRouteResponse> = archiveReadSwitchService.routes()

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveReadSwitchHistory(): List<ArchiveReadSwitchHistoryResponse> = archiveReadSwitchService.history()

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchivePlaceReconciliation(
        @Argument kind: String,
    ): ArchivePlaceReconciliationResponse = archiveReadSwitchService.reconcile(kind)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun backfillArchivePlaces(
        @Argument kind: String,
    ): ArchivePlaceBackfillResponse = archivePlaceBackfillService.backfill(kind)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun changeArchiveReadRoute(
        @Argument kind: String,
        @Argument source: String,
        @Argument reason: String,
    ): ArchiveReadSwitchResponse = archiveReadSwitchService.change(kind, source, reason)
}
