package com.sleekydz86.idolglow.archive.application.dto

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.idolglowissue.domain.ArchivedArticleLink
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "아카이브 검색 결과 한 건. 본문은 담지 않습니다.")
data class ArchiveSearchItem(
    @field:Schema(description = "대상 종류. ARTICLE, SCHOOL, GUIDE_PLACE", example = "ARTICLE")
    val targetType: String,
    @field:Schema(description = "대상 번호")
    val targetId: Long,
    @field:Schema(description = "제목. 학교는 이름")
    val title: String,
    @field:Schema(description = "요약. 학교는 null")
    val summary: String?,
    @field:Schema(description = "태그")
    val tags: List<String>,
    @field:Schema(description = "아카이브 묶음", example = "travel")
    val group: String,
    @field:Schema(description = "하위 메뉴", example = "mustEat")
    val subMenu: String?,
    @field:Schema(description = "회원 전용 글 여부")
    val membersOnly: Boolean,
    @field:Schema(description = "글이 실린 호의 주소. 학교는 null", example = "vol-3")
    val issueSlug: String?,
    @field:Schema(description = "글의 주소. 학교는 null", example = "seongsu-popup")
    val articleSlug: String?,
    @field:Schema(description = "발행 여부. 방문자 검색에서는 항상 true")
    val published: Boolean,
    @field:Schema(description = "안내 장소의 고유 이름. 글과 학교는 null", example = "kimchiTable")
    val placeCode: String? = null,
    @field:Schema(description = "동네 장소의 상위 지역 고유 이름. 그 밖에는 null", example = "seoul")
    val placeParentCode: String? = null,
) {
    companion object {
        fun article(
            hit: ArchiveSearchHit,
            link: ArchivedArticleLink,
            published: Boolean,
        ): ArchiveSearchItem = of(hit, link.issueSlug, link.articleSlug, published)

        fun school(hit: ArchiveSearchHit): ArchiveSearchItem = of(hit, null, null, true)

        fun place(
            hit: ArchiveSearchHit,
            place: ArchiveGuidePlace,
        ): ArchiveSearchItem =
            of(hit, null, null, true).copy(
                title = place.name,
                subMenu = place.kind.name,
                placeCode = place.code,
                placeParentCode = place.parentCode,
            )

        private fun of(
            hit: ArchiveSearchHit,
            issueSlug: String?,
            articleSlug: String?,
            published: Boolean,
        ): ArchiveSearchItem =
            ArchiveSearchItem(
                targetType = hit.targetType.name,
                targetId = hit.targetId,
                title = hit.snapshot.title,
                summary = hit.snapshot.summary,
                tags = hit.snapshot.tags,
                group = hit.snapshot.group,
                subMenu = hit.snapshot.subMenu,
                membersOnly = hit.snapshot.membersOnly,
                issueSlug = issueSlug,
                articleSlug = articleSlug,
                published = published,
            )
    }
}

@Schema(description = "아카이브 검색 결과")
data class ArchiveSearchResponse(
    @field:Schema(description = "앞뒤 공백을 뺀 검색어")
    val query: String,
    val items: List<ArchiveSearchItem>,
)

@Schema(description = "아카이브 검색 색인 다시 만들기 결과")
data class ArchiveSearchReindexResponse(
    @field:Schema(description = "색인에 쓴 문서 수")
    val indexed: Int,
    @field:Schema(description = "색인에 더 높은 버전이 있어 건너뛴 문서 수")
    val stale: Int,
)
