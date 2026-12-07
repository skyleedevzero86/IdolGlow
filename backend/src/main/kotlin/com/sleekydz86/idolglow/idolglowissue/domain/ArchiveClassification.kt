package com.sleekydz86.idolglow.idolglowissue.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType

data class ArchiveClassification(
    val group: ArchiveGroup,
    val subMenu: ArchiveSubMenu?,
    val membersOnly: Boolean,
) {
    companion object {
        fun of(
            groupCode: String,
            subMenuCode: String?,
            membersOnly: Boolean,
        ): ArchiveClassification {
            val group = ArchiveGroup.fromCode(groupCode)
            val subMenu = subMenuCode?.let(ArchiveSubMenu::fromCode)
            val unknownSubMenu = subMenuCode != null && subMenu == null
            if (group == null || unknownSubMenu || !pairs(group, subMenu)) throw invalid()
            return ArchiveClassification(group, subMenu, membersOnly)
        }

        private fun pairs(
            group: ArchiveGroup,
            subMenu: ArchiveSubMenu?,
        ): Boolean = if (subMenu == null) !group.subMenuRequired else subMenu.group == group

        private fun invalid(): CustomException = CustomException(ArchiveExceptionType.CLASSIFICATION_INVALID)
    }
}
