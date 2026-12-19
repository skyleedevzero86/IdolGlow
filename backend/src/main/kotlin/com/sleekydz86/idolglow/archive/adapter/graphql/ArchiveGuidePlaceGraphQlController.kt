package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveGuidePlaceGraphQlController(
    private val archiveGuidePlaceService: ArchiveGuidePlaceService,
) {
    @QueryMapping
    fun archiveGuidePlaces(
        @Argument kind: String,
    ): List<ArchiveGuidePlaceResponse> = archiveGuidePlaceService.findPlaces(kind, publishedOnly = true)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun createArchiveGuidePlace(
        @Argument input: ArchiveGuidePlaceInput,
    ): ArchiveGuidePlaceResponse = archiveGuidePlaceService.createPlace(input)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun updateArchiveGuidePlace(
        @Argument id: Long,
        @Argument input: ArchiveGuidePlaceInput,
    ): ArchiveGuidePlaceResponse = archiveGuidePlaceService.updatePlace(id, input)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun deleteArchiveGuidePlace(
        @Argument id: Long,
    ): Boolean {
        archiveGuidePlaceService.deletePlace(id)
        return true
    }
}
