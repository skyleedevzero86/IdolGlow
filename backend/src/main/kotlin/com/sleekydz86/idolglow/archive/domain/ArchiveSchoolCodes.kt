package com.sleekydz86.idolglow.archive.domain

enum class ArchiveSchoolRegion(
    val code: String,
) {
    SEOUL("seoul"),
    BUSAN("busan"),
    INCHEON("incheon"),
    DAEGU("daegu"),
    JEONJU("jeonju"),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSchoolRegion? = entries.firstOrNull { it.code == code }
    }
}

enum class ArchiveSchoolCourse(
    val code: String,
) {
    REGULAR("regular"),
    SHORT("short"),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSchoolCourse? = entries.firstOrNull { it.code == code }
    }
}

enum class ArchiveSchoolClassTime(
    val code: String,
) {
    MORNING("morning"),
    BOTH("both"),
    AFTERNOON("afternoon"),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSchoolClassTime? = entries.firstOrNull { it.code == code }
    }
}

enum class ArchiveSchoolSeason(
    val code: String,
) {
    SPRING("spring"),
    SUMMER("summer"),
    FALL("fall"),
    WINTER("winter"),
    ;

    companion object {
        fun fromCode(code: String): ArchiveSchoolSeason? = entries.firstOrNull { it.code == code }
    }
}

enum class ArchiveSchoolStatus(
    val code: String,
) {
    UPCOMING("upcoming"),
    OPEN("open"),
    CLOSED("closed"),
}

object ArchiveSchoolOptionCodes {
    val PERKS: Set<String> = setOf("housing", "earlyApply", "consult", "payment")
    val FEATURES: Set<String> = setOf("dormitory", "certified", "excellent", "online")
    val BENEFITS: Set<String> = setOf("noFee", "feeDiscount", "tuitionDiscount")
}
