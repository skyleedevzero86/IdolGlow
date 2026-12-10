package com.sleekydz86.idolglow.idolglowissue.application.dto

import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "기사의 아카이브 분류")
data class ArchiveClassificationResponse(
    @field:Schema(description = "기사 ID")
    val articleId: Long,
    @field:Schema(description = "기사 주소 이름")
    val articleSlug: String,
    @field:Schema(description = "아카이브 묶음. news, travel, glow, guide")
    val group: String?,
    @field:Schema(description = "하위 메뉴. 묶음이 travel, glow 일 때만 있음")
    val subMenu: String?,
    @field:Schema(description = "회원 전용 여부")
    val membersOnly: Boolean,
    @field:Schema(description = "분류가 바뀔 때마다 1씩 커지는 수")
    val version: Long,
) {
    companion object {
        fun from(article: IdolGlowArticle): ArchiveClassificationResponse =
            ArchiveClassificationResponse(
                articleId = article.id,
                articleSlug = article.slug,
                group = article.archiveGroup?.code,
                subMenu = article.archiveSubMenu?.code,
                membersOnly = article.archiveMembersOnly,
                version = article.archiveVersion,
            )
    }
}
