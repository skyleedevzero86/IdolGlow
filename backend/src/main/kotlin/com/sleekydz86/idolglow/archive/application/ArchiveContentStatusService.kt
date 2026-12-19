package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Service
class ArchiveContentStatusService(
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val archiveOutboxRecorder: ArchiveOutboxRecorder,
    private val adminAuditService: AdminAuditService,
) {
    @Transactional
    fun changeSchoolStatus(
        schoolId: Long,
        status: String?,
    ): ArchiveSchoolResponse {
        val next = ArchiveContentStatus.parse(status)
        val school =
            archiveSchoolRepository.findByIdForUpdate(schoolId)
                ?: throw CustomException(ArchiveExceptionType.SCHOOL_NOT_FOUND)
        if (school.changeStatus(next)) {
            val snapshot = school.changeSnapshot().takeIf { school.published }
            archiveOutboxRecorder.recordSchool(school.id, changeTypeOf(school.published), school.version, snapshot)
            val detail = "version=${school.version} status=${school.status}"
            audit("ARCHIVE_SCHOOL_STATUS", "ARCHIVE_SCHOOL", school.id, detail)
        }
        return ArchiveSchoolResponse.from(school, LocalDate.now(IdolGlowDateTimes.ZONE))
    }

    @Transactional
    fun changePlaceStatus(
        placeId: Long,
        status: String?,
    ): ArchiveGuidePlaceResponse {
        val next = ArchiveContentStatus.parse(status)
        val place =
            archiveGuidePlaceRepository.findByIdForUpdate(placeId)
                ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_NOT_FOUND)
        if (place.changeStatus(next)) {
            val snapshot = place.changeSnapshot().takeIf { place.published }
            archiveOutboxRecorder.recordGuidePlace(place.id, changeTypeOf(place.published), place.version, snapshot)
            val detail = "code=${place.code} version=${place.version} status=${place.status}"
            audit("ARCHIVE_GUIDE_PLACE_STATUS", "ARCHIVE_GUIDE_PLACE", place.id, detail)
        }
        return ArchiveGuidePlaceResponse.from(place)
    }

    private fun changeTypeOf(published: Boolean): ArchiveChangeType =
        if (published) ArchiveChangeType.UPDATED else ArchiveChangeType.DELETED

    private fun audit(
        actionCode: String,
        targetType: String,
        targetId: Long,
        detail: String,
    ) {
        adminAuditService.log(actionCode = actionCode, targetType = targetType, targetId = targetId, detail = detail)
    }
}
