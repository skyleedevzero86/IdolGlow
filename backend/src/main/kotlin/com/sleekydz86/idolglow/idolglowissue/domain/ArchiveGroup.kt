package com.sleekydz86.idolglow.idolglowissue.domain

enum class ArchiveGroup(
    val code: String,
    val subMenuRequired: Boolean,
) {
    NEWS("news", false),
    TRAVEL("travel", true),
    GLOW("glow", true),
    GUIDE("guide", false),
    ;

    companion object {
        fun fromCode(code: String): ArchiveGroup? = entries.firstOrNull { it.code == code }
    }
}
