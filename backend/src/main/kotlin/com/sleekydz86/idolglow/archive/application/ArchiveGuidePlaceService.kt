package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceDraft
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class ArchiveGuidePlaceService(
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val adminAuditService: AdminAuditService,
    private val archiveOutboxRecorder: ArchiveOutboxRecorder,
) {
    fun findPlaces(
        kind: String?,
        publishedOnly: Boolean = false,
    ): List<ArchiveGuidePlaceResponse> {
        val parsed = ArchiveGuidePlaceKind.parse(kind)
        val places =
            if (publishedOnly) {
                archiveGuidePlaceRepository.findPublishedByKind(parsed)
            } else {
                archiveGuidePlaceRepository.findByKind(parsed)
            }
        return places.map(ArchiveGuidePlaceResponse::from)
    }

    @Transactional
    fun createPlace(input: ArchiveGuidePlaceInput): ArchiveGuidePlaceResponse {
        val draft = input.toDraft()
        checkParent(draft)
        if (archiveGuidePlaceRepository.existsByKindAndCode(draft.kind, draft.code)) {
            throw CustomException(ArchiveExceptionType.GUIDE_PLACE_DUPLICATE)
        }
        val status = input.status?.let(ArchiveContentStatus::parse) ?: ArchiveContentStatus.PUBLISHED
        val saved = saveNew(draft, status)
        if (saved.published) record(saved, ArchiveChangeType.CREATED)
        audit("ARCHIVE_GUIDE_PLACE_CREATE", saved)
        return ArchiveGuidePlaceResponse.from(saved)
    }

    @Transactional
    fun updatePlace(
        placeId: Long,
        input: ArchiveGuidePlaceInput,
    ): ArchiveGuidePlaceResponse {
        val draft = input.toDraft()
        val place = getPlaceForUpdate(placeId)
        checkParent(draft)
        place.update(draft)
        if (place.published) record(place, ArchiveChangeType.UPDATED)
        audit("ARCHIVE_GUIDE_PLACE_UPDATE", place)
        return ArchiveGuidePlaceResponse.from(place)
    }

    @Transactional
    fun deletePlace(placeId: Long) {
        val place = getPlaceForUpdate(placeId)
        if (hasSpots(place)) throw CustomException(ArchiveExceptionType.GUIDE_PLACE_IN_USE)
        place.version += 1
        archiveGuidePlaceRepository.delete(place)
        record(place, ArchiveChangeType.DELETED)
        audit("ARCHIVE_GUIDE_PLACE_DELETE", place)
    }

    private fun saveNew(
        draft: ArchiveGuidePlaceDraft,
        status: ArchiveContentStatus,
    ): ArchiveGuidePlace =
        try {
            archiveGuidePlaceRepository.save(ArchiveGuidePlace.create(draft, status))
        } catch (e: DataIntegrityViolationException) {
            if (!e.mostSpecificCause.message.orEmpty().contains(UNIQUE_KIND_CODE)) throw e
            throw CustomException(ArchiveExceptionType.GUIDE_PLACE_DUPLICATE).apply { initCause(e) }
        }

    private fun record(
        place: ArchiveGuidePlace,
        changeType: ArchiveChangeType,
    ) {
        val snapshot = place.changeSnapshot().takeIf { changeType != ArchiveChangeType.DELETED }
        archiveOutboxRecorder.recordGuidePlace(place.id, changeType, place.version, snapshot)
    }

    private fun checkParent(draft: ArchiveGuidePlaceDraft) {
        val parentCode = draft.parentCode ?: return
        archiveGuidePlaceRepository.findByKindAndCodeForUpdate(ArchiveGuidePlaceKind.AREA_REGION, parentCode)
            ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)
    }

    private fun hasSpots(place: ArchiveGuidePlace): Boolean =
        place.kind == ArchiveGuidePlaceKind.AREA_REGION &&
            archiveGuidePlaceRepository.existsByKindAndParentCode(ArchiveGuidePlaceKind.AREA_SPOT, place.code)

    private fun getPlaceForUpdate(placeId: Long): ArchiveGuidePlace =
        archiveGuidePlaceRepository.findByIdForUpdate(placeId)
            ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_NOT_FOUND)

    private fun audit(
        actionCode: String,
        place: ArchiveGuidePlace,
    ) {
        adminAuditService.log(
            actionCode = actionCode,
            targetType = "ARCHIVE_GUIDE_PLACE",
            targetId = place.id,
            detail = "kind=${place.kind} code=${place.code} version=${place.version} status=${place.status}",
        )
    }

    private companion object {
        const val UNIQUE_KIND_CODE = "uk_archive_guide_places_kind_code"
    }
}
