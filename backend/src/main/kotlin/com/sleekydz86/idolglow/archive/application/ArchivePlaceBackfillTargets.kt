package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlaceProjectionReadPort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class ArchivePlaceBackfillTargets(
    private val archivePlaceProjectionReadPort: ArchivePlaceProjectionReadPort,
) {
    @Transactional(readOnly = true)
    fun idsOf(kind: ArchiveGuidePlaceKind): List<Long> {
        val originals =
            archivePlaceProjectionReadPort
                .findPairs(kind)
                .filter { it.place.published || it.projection?.deleted == false }
                .map { it.place.id }
        return originals + archivePlaceProjectionReadPort.findOrphans(kind).map { it.targetId }
    }
}
