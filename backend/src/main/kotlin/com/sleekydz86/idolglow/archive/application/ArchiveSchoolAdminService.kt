package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolPageResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class ArchiveSchoolAdminService(
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val adminAuditService: AdminAuditService,
    private val archiveOutboxRecorder: ArchiveOutboxRecorder,
) {
    fun findSchools(
        page: Int,
        size: Int,
    ): ArchiveSchoolPageResponse {
        val safePage = page.coerceAtLeast(FIRST_PAGE)
        val safeSize = size.coerceIn(1, MAX_SIZE)
        val today = today()
        val items = archiveSchoolRepository.findPage(safePage - FIRST_PAGE, safeSize)
        return ArchiveSchoolPageResponse(
            items = items.map { ArchiveSchoolResponse.from(it, today) },
            totalCount = archiveSchoolRepository.count(),
            page = safePage,
            size = safeSize,
        )
    }

    fun findSchool(schoolId: Long): ArchiveSchoolResponse = ArchiveSchoolResponse.from(getSchool(schoolId), today())

    @Transactional
    fun createSchool(input: ArchiveSchoolInput): ArchiveSchoolResponse {
        val saved = archiveSchoolRepository.save(ArchiveSchool.create(input.toDraft()))
        record(saved, ArchiveChangeType.CREATED)
        audit("ARCHIVE_SCHOOL_CREATE", saved)
        return ArchiveSchoolResponse.from(saved, today())
    }

    @Transactional
    fun updateSchool(
        schoolId: Long,
        input: ArchiveSchoolInput,
    ): ArchiveSchoolResponse {
        val draft = input.toDraft()
        val school = getSchoolForUpdate(schoolId)
        if (!school.update(draft)) return ArchiveSchoolResponse.from(school, today())
        record(school, ArchiveChangeType.UPDATED)
        audit("ARCHIVE_SCHOOL_UPDATE", school)
        return ArchiveSchoolResponse.from(school, today())
    }

    @Transactional
    fun deleteSchool(schoolId: Long) {
        val school = getSchoolForUpdate(schoolId)
        val deletedVersion = school.retire()
        archiveSchoolRepository.delete(school)
        archiveOutboxRecorder.recordSchool(school.id, ArchiveChangeType.DELETED, deletedVersion, null)
        audit("ARCHIVE_SCHOOL_DELETE", school)
    }

    private fun getSchool(schoolId: Long): ArchiveSchool =
        archiveSchoolRepository.findById(schoolId)
            ?: throw CustomException(ArchiveExceptionType.SCHOOL_NOT_FOUND)

    private fun getSchoolForUpdate(schoolId: Long): ArchiveSchool =
        archiveSchoolRepository.findByIdForUpdate(schoolId)
            ?: throw CustomException(ArchiveExceptionType.SCHOOL_NOT_FOUND)

    private fun record(
        school: ArchiveSchool,
        changeType: ArchiveChangeType,
    ) {
        archiveOutboxRecorder.recordSchool(school.id, changeType, school.version, school.changeSnapshot())
    }

    private fun audit(
        actionCode: String,
        school: ArchiveSchool,
    ) {
        adminAuditService.log(
            actionCode = actionCode,
            targetType = "ARCHIVE_SCHOOL",
            targetId = school.id,
            detail = "version=${school.version}",
        )
    }

    private fun today(): LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    companion object {
        private const val FIRST_PAGE = 1
        private const val MAX_SIZE = 50
    }
}
