package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceProductService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceQueryService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceStatsService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewService
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceRankingResponse
import org.springframework.graphql.data.method.annotation.ContextValue
import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceProductResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReviewResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceStatsResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceVisitor
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveGuidePlaceGraphQlController(
    private val archiveGuidePlaceService: ArchiveGuidePlaceService,
    private val archivePlaceQueryService: ArchivePlaceQueryService,
    private val archivePlaceStatsService: ArchivePlaceStatsService,
    private val archivePlaceProductService: ArchivePlaceProductService,
    private val archivePlaceViewService: ArchivePlaceViewService,
) {
    @QueryMapping
    fun archiveGuidePlaces(
        @Argument kind: String,
    ): List<ArchiveGuidePlaceResponse> = archivePlaceQueryService.findPublished(kind)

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

    @QueryMapping
    fun archiveGuidePlaceStats(
        @Argument kind: String,
    ): ArchivePlaceStatsResponse = archivePlaceStatsService.stats(kind)

    @QueryMapping
    fun archiveGuidePlaceReviews(
        @Argument kind: String,
        @Argument size: Int?,
    ): List<ArchivePlaceReviewResponse> = archivePlaceStatsService.reviews(kind, size)

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun archiveGuidePlaceProducts(
        @Argument id: Long,
    ): List<ArchivePlaceProductResponse> = archivePlaceProductService.findLinks(id)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun replaceArchiveGuidePlaceProducts(
        @Argument id: Long,
        @Argument productIds: List<Long>,
    ): List<ArchivePlaceProductResponse> = archivePlaceProductService.replaceLinks(id, productIds)

    @QueryMapping
    fun archiveGuidePlaceRanking(
        @Argument kind: String,
        @Argument locale: String,
    ): ArchivePlaceRankingResponse = archivePlaceViewService.ranking(kind, locale)

    @MutationMapping
    fun recordArchiveGuidePlaceView(
        @Argument placeId: Long,
        @Argument locale: String,
        @ContextValue(name = ArchiveVisitorGraphQlInterceptor.VISITOR_COOKIE) visitorCookie: String,
        @ContextValue(name = ArchiveVisitorGraphQlInterceptor.VISITOR_ADDRESS) visitorAddress: String,
    ): Boolean {
        val visitor = ArchivePlaceVisitor(visitorCookie.ifBlank { null }, visitorAddress)
        archivePlaceViewService.record(placeId, locale, visitor)
        return true
    }
}
