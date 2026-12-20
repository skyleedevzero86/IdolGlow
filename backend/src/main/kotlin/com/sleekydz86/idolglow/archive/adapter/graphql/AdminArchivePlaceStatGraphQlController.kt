package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchivePlaceStatsService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceStatResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminArchivePlaceStatGraphQlController(
    private val archivePlaceStatsService: ArchivePlaceStatsService,
) {
    @QueryMapping
    fun archiveGuidePlaceStat(
        @Argument id: Long,
    ): ArchivePlaceStatResponse = archivePlaceStatsService.placeStat(id)
}
