package com.sleekydz86.idolglow.archive.application.port.out

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveReadRoute
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource

data class ArchivePublishedPlaceRow(
    val placeId: Long,
    val originalVersion: Long,
    val projectedVersion: Long?,
    val deleted: Boolean,
    val content: String?,
)

data class ArchivePlacePair(
    val place: ArchiveGuidePlace,
    val projection: ArchiveMetaProjection?,
)

interface ArchivePlaceProjectionReadPort {
    fun findPublishedRows(kind: ArchiveGuidePlaceKind): List<ArchivePublishedPlaceRow>

    fun findPairs(kind: ArchiveGuidePlaceKind): List<ArchivePlacePair>

    fun findOrphans(kind: ArchiveGuidePlaceKind): List<ArchiveMetaProjection>
}

interface ArchiveReadRoutePort {
    fun currentSource(kind: ArchiveGuidePlaceKind): ArchiveReadSource

    fun findAll(): List<ArchiveReadRoute>

    fun findForUpdate(kind: ArchiveGuidePlaceKind): ArchiveReadRoute?

    fun insert(route: ArchiveReadRoute): ArchiveReadRoute

    fun storeChange()
}
