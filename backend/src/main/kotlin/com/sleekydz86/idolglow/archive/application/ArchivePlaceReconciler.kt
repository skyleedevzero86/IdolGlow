package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceDifference
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceDifferenceCount
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReconciliationResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlacePair
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlaceProjectionReadPort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class ArchivePlaceReconciler(
    private val archivePlaceProjectionReadPort: ArchivePlaceProjectionReadPort,
    private val archivePlaceContentCodec: ArchivePlaceContentCodec,
) {
    @Transactional(readOnly = true)
    fun reconcile(
        kind: ArchiveGuidePlaceKind,
        differenceLimit: Int = DIFFERENCE_LIMIT,
    ): ArchivePlaceReconciliationResponse {
        val pairs = archivePlaceProjectionReadPort.findPairs(kind)
        val differences = pairs.mapNotNull(::differenceOf)
        val orphans =
            archivePlaceProjectionReadPort.findOrphans(kind).map {
                ArchivePlaceDifference(it.targetId, NOT_DELETED, emptyList(), null)
            }
        val all = differences + orphans
        return ArchivePlaceReconciliationResponse(
            kind = kind.name,
            originals = pairs.size,
            published = pairs.count { it.place.published },
            same = pairs.size - differences.size,
            different = all.size,
            counts = all.groupingBy { it.reason }.eachCount().map { ArchivePlaceDifferenceCount(it.key, it.value) },
            differences = all.take(differenceLimit),
        )
    }

    private fun differenceOf(pair: ArchivePlacePair): ArchivePlaceDifference? {
        val (place, projection) = pair
        return when {
            !place.published -> stateDifference(place, NOT_HIDDEN).takeIf { projection?.deleted == false }
            projection == null -> stateDifference(place, MISSING)
            projection.deleted -> stateDifference(place, WRONGLY_DELETED)
            projection.version != place.version -> stateDifference(place, VERSION)
            else -> contentDifference(pair)
        }
    }

    private fun stateDifference(
        place: ArchiveGuidePlace,
        reason: String,
    ): ArchivePlaceDifference = ArchivePlaceDifference(place.id, reason, emptyList(), place.updatedAt)

    private fun contentDifference(pair: ArchivePlacePair): ArchivePlaceDifference? {
        val (place, projection) = pair
        val projected =
            archivePlaceContentCodec.decode(projection?.content)
                ?: return ArchivePlaceDifference(place.id, INVALID_CONTENT, emptyList(), null)
        val metaFields =
            listOfNotNull(
                "title".takeIf { projection?.title != place.name },
                "projectionTags".takeIf { projection?.tags != place.tags },
                "projectionKind".takeIf { projection?.archiveSubMenu != place.kind.name },
            )
        val fields = differentFields(ArchiveGuidePlaceResponse.from(place), projected) + metaFields
        return if (fields.isEmpty()) null else ArchivePlaceDifference(place.id, CONTENT, fields, null)
    }

    private fun differentFields(
        original: ArchiveGuidePlaceResponse,
        projected: ArchiveGuidePlaceResponse,
    ): List<String> = FIELDS.filter { (_, read) -> read(original) != read(projected) }.map { it.first }

    companion object {
        const val MISSING: String = "MISSING"
        const val WRONGLY_DELETED: String = "WRONGLY_DELETED"
        const val VERSION: String = "VERSION"
        const val INVALID_CONTENT: String = "INVALID_CONTENT"
        const val CONTENT: String = "CONTENT"
        const val NOT_HIDDEN: String = "NOT_HIDDEN"
        const val NOT_DELETED: String = "NOT_DELETED"
        private const val DIFFERENCE_LIMIT = 100
        private val FIELDS: List<Pair<String, (ArchiveGuidePlaceResponse) -> Any?>> =
            listOf(
                "id" to { it.id },
                "kind" to { it.kind },
                "code" to { it.code },
                "parentCode" to { it.parentCode },
                "category" to { it.category },
                "name" to { it.name },
                "price" to { it.price },
                "latitude" to { it.latitude },
                "longitude" to { it.longitude },
                "imageUrls" to { it.imageUrls },
                "tags" to { it.tags },
                "displayOrder" to { it.displayOrder },
                "version" to { it.version },
                "contentStatus" to { it.contentStatus },
            )
    }
}
