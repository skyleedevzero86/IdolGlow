package com.sleekydz86.idolglow.archive.application.port.out

import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType

interface ArchiveSearchTranslationPort {
    fun visibleFor(
        targetType: ArchiveTargetType,
        targetIds: Collection<Long>,
    ): Map<Long, Map<String, ArchiveSearchTranslation>>
}
