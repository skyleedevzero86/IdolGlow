package com.sleekydz86.idolglow.archive.domain

import java.util.Locale

enum class ArchiveGuidePlaceKind {
    FOOD,
    METRO,
    AREA_REGION,
    AREA_SPOT,
    ACADEMY,
    ;

    companion object {
        fun parse(raw: String?): ArchiveGuidePlaceKind {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT)?.replace('-', '_')
            val kind = entries.firstOrNull { it.name == normalized }
            ArchiveGuidePlaceRules.check(kind != null)
            return kind!!
        }
    }
}
