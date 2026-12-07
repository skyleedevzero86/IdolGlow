package com.sleekydz86.idolglow.idolglowissue.application.dto

data class ArchiveClassificationCommand(
    val group: String,
    val subMenu: String?,
    val membersOnly: Boolean,
)
