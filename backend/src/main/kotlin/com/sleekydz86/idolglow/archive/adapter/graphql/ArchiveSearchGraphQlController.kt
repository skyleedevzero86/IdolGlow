package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveSearchQueryService
import com.sleekydz86.idolglow.archive.application.ArchiveSearchReconcileService
import com.sleekydz86.idolglow.archive.application.ArchiveSearchReindexService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReconcileResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReindexResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchRepairResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveSearchGraphQlController(
    private val archiveSearchQueryService: ArchiveSearchQueryService,
    private val archiveSearchReindexService: ArchiveSearchReindexService,
    private val archiveSearchReconcileService: ArchiveSearchReconcileService,
) {
    @QueryMapping
    fun archiveSearch(
        @Argument q: String?,
        @Argument size: Int?,
        @Argument group: String?,
        @Argument subMenu: String?,
        @Argument targetType: String?,
    ): ArchiveSearchResponse {
        val filter = ArchiveArticleFilter.of(group, subMenu)
        return archiveSearchQueryService.searchForVisitors(q, size, filter, ArchiveTargetType.ofSearchCode(targetType))
    }

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveSearch(
        @Argument q: String?,
        @Argument size: Int?,
        @Argument group: String?,
        @Argument subMenu: String?,
        @Argument targetType: String?,
    ): ArchiveSearchResponse {
        val filter = ArchiveArticleFilter.of(group, subMenu)
        return archiveSearchQueryService.searchForAdmins(q, size, filter, ArchiveTargetType.ofSearchCode(targetType))
    }

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun reindexArchiveSearch(): ArchiveSearchReindexResponse = archiveSearchReindexService.reindexAll()

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveSearchReconcile(): ArchiveSearchReconcileResponse = archiveSearchReconcileService.reconcile()

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun repairArchiveSearch(): ArchiveSearchRepairResponse = archiveSearchReconcileService.repair()

    @SchemaMapping(typeName = "ArchiveSearchReconcileResult", field = "samples")
    fun samples(result: ArchiveSearchReconcileResponse): List<ArchiveSearchDriftSample> =
        result.samples.map { (kind, documentIds) -> ArchiveSearchDriftSample(kind, documentIds) }
}

data class ArchiveSearchDriftSample(
    val kind: String,
    val documentIds: List<String>,
)
