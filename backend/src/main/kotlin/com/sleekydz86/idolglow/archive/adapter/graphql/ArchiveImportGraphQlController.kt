package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveContentStatusService
import com.sleekydz86.idolglow.archive.application.ArchiveLegacyImportService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportReconciliationResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveImportGraphQlController(
    private val archiveLegacyImportService: ArchiveLegacyImportService,
    private val archiveContentStatusService: ArchiveContentStatusService,
) {
    @PreAuthorize("hasAnyRole('OPERATOR','APPROVER','ADMIN')")
    @QueryMapping
    fun archiveImportReconciliation(): ArchiveImportReconciliationResponse = archiveLegacyImportService.reconcile()

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun changeArchiveSchoolStatus(
        @Argument id: Long,
        @Argument status: String,
    ): ArchiveSchoolResponse = archiveContentStatusService.changeSchoolStatus(id, status)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun changeArchiveGuidePlaceStatus(
        @Argument id: Long,
        @Argument status: String,
    ): ArchiveGuidePlaceResponse = archiveContentStatusService.changePlaceStatus(id, status)
}
