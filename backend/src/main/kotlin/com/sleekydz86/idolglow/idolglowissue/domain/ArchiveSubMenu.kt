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
    GUIDE_SEOUL_METRO("seoulMetro", ArchiveGroup.GUIDE),
    GUIDE_K_FOOD("kFood", ArchiveGroup.GUIDE),
    GUIDE_STAY("stay", ArchiveGroup.GUIDE),
    GUIDE_TRANSPORT("transport", ArchiveGroup.GUIDE),
    GUIDE_EXCHANGE("exchange", ArchiveGroup.GUIDE),
    GUIDE_VISA("visa", ArchiveGroup.GUIDE),
    GUIDE_HOT_AREAS("hotAreas", ArchiveGroup.GUIDE),
    GUIDE_FOOD_DELIVERY("foodDelivery", ArchiveGroup.GUIDE),
    GUIDE_CULTURE("culture", ArchiveGroup.GUIDE),
    GUIDE_TAX_REFUND("taxRefund", ArchiveGroup.GUIDE),
    GUIDE_ENTRY_EXIT("entryExit", ArchiveGroup.GUIDE),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSubMenu? = entries.firstOrNull { it.code == code }
    }
}
