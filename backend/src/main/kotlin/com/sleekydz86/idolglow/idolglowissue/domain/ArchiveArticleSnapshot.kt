package com.sleekydz86.idolglow.idolglowissue.domain

data class ArchiveArticleSnapshot(
    val title: String,
    val summary: String,
    val tags: List<String>,
    val group: ArchiveGroup?,
    val subMenu: ArchiveSubMenu?,
    val membersOnly: Boolean,
)
