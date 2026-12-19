package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportRowResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveImportPlaceRow
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRef
import com.sleekydz86.idolglow.archive.domain.ArchiveImportSchoolRow
import com.sleekydz86.idolglow.archive.domain.ArchiveImportTemplateRow
import com.sleekydz86.idolglow.archive.domain.ArchiveImportVerdict
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolDraft
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import org.springframework.stereotype.Component

@Component
class ArchiveImportRowJudge(
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
) {
    fun findPlace(row: ArchiveImportPlaceRow): ArchiveGuidePlace? =
        archiveGuidePlaceRepository.findByKindAndCode(ArchiveGuidePlaceKind.parse(row.kind), row.code)

    fun schoolRow(
        row: ArchiveImportSchoolRow,
        ref: ArchiveImportRef?,
    ): ArchiveImportRowResponse {
        val judged =
            try {
                judgeSchool(row.school.toDraft(), ref)
            } catch (exception: CustomException) {
                Judged(ArchiveImportVerdict.INVALID, ref?.targetId, exception.getExceptionType().errorCode)
            }
        return result(row.sourceKey, SCHOOL, row.school.name, judged, ref)
    }

    private fun judgeSchool(
        draft: ArchiveSchoolDraft,
        ref: ArchiveImportRef?,
    ): Judged {
        if (ref == null) return Judged(ArchiveImportVerdict.NEW, null, null)
        val school = archiveSchoolRepository.findById(ref.targetId)
        return when {
            school == null -> Judged(ArchiveImportVerdict.DIFFERENT, ref.targetId, TARGET_DELETED)
            !school.sameAs(draft) -> Judged(ArchiveImportVerdict.DIFFERENT, school.id, CONTENT_CHANGED)
            school.published -> Judged(ArchiveImportVerdict.SAME, school.id, null)
            else -> Judged(ArchiveImportVerdict.DIFFERENT, school.id, "status=${school.status}")
        }
    }

    fun placeRow(
        row: ArchiveImportPlaceRow,
        ref: ArchiveImportRef?,
    ): ArchiveImportRowResponse {
        val judged =
            try {
                judgePlace(row, findPlace(row))
            } catch (exception: CustomException) {
                Judged(ArchiveImportVerdict.INVALID, null, exception.getExceptionType().errorCode)
            }
        return result(row.sourceKey, PLACE, "${row.kind}:${row.code}", judged, ref)
    }

    private fun judgePlace(
        row: ArchiveImportPlaceRow,
        place: ArchiveGuidePlace?,
    ): Judged {
        if (place == null) return Judged(ArchiveImportVerdict.MISSING, null, NOT_IN_DB)
        val parentDifference = listOfNotNull("parentCode".takeIf { row.parentCode != place.parentCode })
        val differences = row.fields.differencesFrom(place) + parentDifference
        val verdict = if (differences.isEmpty()) ArchiveImportVerdict.SAME else ArchiveImportVerdict.DIFFERENT
        return Judged(verdict, place.id, differences.joinToString(",").ifEmpty { null })
    }

    fun templateRow(row: ArchiveImportTemplateRow): ArchiveImportRowResponse =
        ArchiveImportRowResponse(
            sourceKey = row.sourceKey,
            targetType = TEMPLATE,
            verdict = ArchiveImportVerdict.EXCLUDED.name,
            targetId = null,
            title = row.title,
            reason = row.reason,
            mapped = false,
        )

    private fun result(
        sourceKey: String,
        targetType: String,
        title: String,
        judged: Judged,
        ref: ArchiveImportRef?,
    ): ArchiveImportRowResponse =
        ArchiveImportRowResponse(
            sourceKey = sourceKey,
            targetType = targetType,
            verdict = judged.verdict.name,
            targetId = judged.targetId,
            title = title,
            reason = judged.reason,
            mapped = ref != null,
        )

    private data class Judged(
        val verdict: ArchiveImportVerdict,
        val targetId: Long?,
        val reason: String?,
    )

    companion object {
        val SCHOOL: String = ArchiveTargetType.SCHOOL.name
        val PLACE: String = ArchiveTargetType.GUIDE_PLACE.name
        const val TEMPLATE: String = "TEMPLATE_ARTICLE"
        const val TARGET_DELETED: String = "TARGET_DELETED"
        const val CONTENT_CHANGED: String = "CONTENT_CHANGED"
        const val NOT_IN_DB: String = "NOT_IN_DB"
    }
}
