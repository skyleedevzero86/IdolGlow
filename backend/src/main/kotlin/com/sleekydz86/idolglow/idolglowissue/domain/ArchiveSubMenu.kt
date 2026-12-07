package com.sleekydz86.idolglow.idolglowissue.domain

enum class ArchiveSubMenu(
    val code: String,
    val group: ArchiveGroup,
) {
    MUST_EAT("mustEat", ArchiveGroup.TRAVEL),
    TRAVEL_EXPERIENCE("travelExperience", ArchiveGroup.TRAVEL),
    TRAVEL_LODGING("travelLodging", ArchiveGroup.TRAVEL),
    TRAVEL_TRANSPORT("travelTransport", ArchiveGroup.TRAVEL),
    SCHOOL_EXPERIENCE("schoolExperience", ArchiveGroup.GLOW),
    ACADEMY("academy", ArchiveGroup.GLOW),
    GLOW_RECOMMENDED_COURSE("glowRecommendedCourse", ArchiveGroup.GLOW),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSubMenu? = entries.firstOrNull { it.code == code }
    }
}
