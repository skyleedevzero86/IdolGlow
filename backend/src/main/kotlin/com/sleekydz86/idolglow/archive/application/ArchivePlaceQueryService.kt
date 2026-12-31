package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlaceProjectionReadPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePublishedPlaceRow
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveReadRoutePort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap

@Service
class ArchivePlaceQueryService(
    private val archiveGuidePlaceService: ArchiveGuidePlaceService,
    private val archiveReadRoutePort: ArchiveReadRoutePort,
    private val archivePlaceProjectionReadPort: ArchivePlaceProjectionReadPort,
    private val archivePlaceContentCodec: ArchivePlaceContentCodec,
    private val archivePlaceReadMetrics: ArchivePlaceReadMetrics,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val lastWarned = ConcurrentHashMap<String, Long>()

    fun findPublished(rawKind: String?): List<ArchiveGuidePlaceResponse> {
        val kind = ArchiveGuidePlaceKind.parse(rawKind)
        if (sourceOf(kind) == ArchiveReadSource.PROJECTION) {
            projected(kind)?.let {
                archivePlaceReadMetrics.served(kind, ArchivePlaceReadMetrics.PROJECTION)
                return it
            }
        } else {
            archivePlaceReadMetrics.served(kind, ArchivePlaceReadMetrics.ORIGINAL)
        }
        return archiveGuidePlaceService.findPlaces(kind.name, publishedOnly = true)
    }

    private fun sourceOf(kind: ArchiveGuidePlaceKind): ArchiveReadSource =
        try {
            archiveReadRoutePort.currentSource(kind)
        } catch (e: DataAccessException) {
            log.warn("안내 장소 읽기 경로를 읽지 못해 원본에서 읽습니다. kind={}", kind, e)
            ArchiveReadSource.ORIGINAL
        }

    private fun projected(kind: ArchiveGuidePlaceKind): List<ArchiveGuidePlaceResponse>? =
        rowsOf(kind)?.let { rows -> rows.map { trusted(kind, it) ?: return null } }

    private fun rowsOf(kind: ArchiveGuidePlaceKind): List<ArchivePublishedPlaceRow>? =
        try {
            archivePlaceProjectionReadPort.findPublishedRows(kind)
        } catch (e: DataAccessException) {
            if (firstInInterval("$kind:${ArchivePlaceReadMetrics.ERROR}")) {
                log.warn("안내 장소 조회용 데이터를 읽지 못해 원본에서 읽습니다. kind={}", kind, e)
            }
            archivePlaceReadMetrics.fellBack(kind, ArchivePlaceReadMetrics.ERROR)
            null
        }

    private fun trusted(
        kind: ArchiveGuidePlaceKind,
        row: ArchivePublishedPlaceRow,
    ): ArchiveGuidePlaceResponse? {
        val reason =
            when {
                row.projectedVersion == null -> ArchivePlaceReconciler.MISSING
                row.deleted -> ArchivePlaceReconciler.WRONGLY_DELETED
                row.projectedVersion != row.originalVersion -> ArchivePlaceReconciler.VERSION
                else -> null
            }
        val place = if (reason == null) archivePlaceContentCodec.decode(row.content) else null
        if (place != null && place.belongsTo(kind, row)) return place
        val cause = reason ?: ArchivePlaceReconciler.INVALID_CONTENT
        if (firstInInterval("$kind:$cause")) {
            log.warn(
                "안내 장소 조회용 데이터가 원본과 맞지 않아 원본에서 읽습니다. kind={} placeId={} reason={}",
                kind,
                row.placeId,
                cause,
            )
        }
        archivePlaceReadMetrics.fellBack(kind, cause)
        return null
    }

    private fun firstInInterval(key: String): Boolean {
        val now = System.nanoTime()
        val last = lastWarned.putIfAbsent(key, now) ?: return true
        return now - last >= WARN_INTERVAL_NANOS && lastWarned.replace(key, last, now)
    }

    private fun ArchiveGuidePlaceResponse.belongsTo(
        expectedKind: ArchiveGuidePlaceKind,
        row: ArchivePublishedPlaceRow,
    ): Boolean =
        id == row.placeId &&
            version == row.originalVersion &&
            kind == expectedKind.name &&
            contentStatus == PUBLISHED

    companion object {
        private const val PUBLISHED = "PUBLISHED"
        private const val WARN_INTERVAL_NANOS = 60_000_000_000L
    }
}
