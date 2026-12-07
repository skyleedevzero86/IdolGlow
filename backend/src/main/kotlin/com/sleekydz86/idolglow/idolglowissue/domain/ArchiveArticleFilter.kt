package com.sleekydz86.idolglow.idolglowissue.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType

data class ArchiveArticleFilter(
    val group: ArchiveGroup?,
    val subMenu: ArchiveSubMenu?,
) {
    companion object {
        val NONE = ArchiveArticleFilter(null, null)

        fun of(
            groupCode: String?,
            subMenuCode: String?,
        ): ArchiveArticleFilter {
            if (groupCode == null && subMenuCode == null) return NONE
            val group = groupCode?.let(ArchiveGroup::fromCode)
            val subMenu = subMenuCode?.let(ArchiveSubMenu::fromCode)
            val unknownSubMenu = subMenuCode != null && subMenu == null
            val otherGroup = subMenu != null && subMenu.group != group
            if (group == null || unknownSubMenu || otherGroup) {
                throw CustomException(ArchiveExceptionType.CLASSIFICATION_INVALID)
            }
            return ArchiveArticleFilter(group, subMenu)
        }
    }
}
