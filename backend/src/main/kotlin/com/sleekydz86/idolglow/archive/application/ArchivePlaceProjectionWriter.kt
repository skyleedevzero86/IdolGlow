package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveMetaProjectionPort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

@Component
class ArchivePlaceProjectionWriter(
    private val archiveMetaProjectionPort: ArchiveMetaProjectionPort,
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val archivePlaceContentCodec: ArchivePlaceContentCodec,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun lockOriginal(placeId: Long) {
        archiveGuidePlaceRepository.findByIdForUpdate(placeId)
    }

    @Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED)
    fun syncFromOriginal(
        placeId: Long,
        receivedVersion: Long = 0,
    ): Boolean {
        val place = archiveGuidePlaceRepository.findByIdForUpdate(placeId)
        val current = archiveMetaProjectionPort.findForUpdate(ArchiveTargetType.GUIDE_PLACE, placeId)
        if (place == null || !place.published) {
            return markDeleted(current, placeId, maxOf(receivedVersion, place?.version ?: 0))
        }
        return store(current, place)
    }

    private fun store(
        current: ArchiveMetaProjection?,
        place: ArchiveGuidePlace,
    ): Boolean {
        val content = archivePlaceContentCodec.encode(place)
        if (current != null && (current.version > place.version || current.holdsPlace(place, content))) return false
        val target = current ?: newProjection(place)
        target.applyPlace(place, content)
        archiveMetaProjectionPort.save(target)
        return true
    }

    private fun newProjection(place: ArchiveGuidePlace): ArchiveMetaProjection =
        ArchiveMetaProjection.from(ArchiveTargetType.GUIDE_PLACE, place.id, place.version, place.changeSnapshot())

    private fun markDeleted(
        current: ArchiveMetaProjection?,
        placeId: Long,
        version: Long,
    ): Boolean {
        if (current != null && current.deleted && current.version >= version) return false
        val target = current ?: ArchiveMetaProjection.deletedMark(ArchiveTargetType.GUIDE_PLACE, placeId, version)
        target.markDeleted(maxOf(target.version, version))
        archiveMetaProjectionPort.save(target)
        return true
    }
}
