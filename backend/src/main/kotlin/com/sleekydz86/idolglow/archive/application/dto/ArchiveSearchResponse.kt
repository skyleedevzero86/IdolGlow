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

@Schema(description = "아카이브 DB 와 검색 색인 대조 결과. 대상 ID 는 유형마다 최대 20개만 보인다")
data class ArchiveSearchReconcileResponse(
    @field:Schema(description = "DB 기준 색인돼야 하는 문서 수")
    val expected: Int,
    @field:Schema(description = "색인에서 삭제 표시가 없는 문서 수")
    val indexedLive: Int,
    @field:Schema(description = "DB 에는 공개인데 색인에 없거나 삭제 표시된 수")
    val missing: Int,
    @field:Schema(description = "색인 버전이 DB 버전과 다른 수")
    val versionMismatch: Int,
    @field:Schema(description = "버전은 같고 공개 번역이 다른 수")
    val translationMismatch: Int,
    @field:Schema(description = "색인에는 살아 있는데 DB 에서 공개가 아닌 수")
    val orphan: Int,
    @field:Schema(description = "유형별 대상 ID 예시")
    val samples: Map<String, List<String>>,
)

@Schema(description = "아카이브 검색 색인 부분 복구 결과")
data class ArchiveSearchRepairResponse(
    val before: ArchiveSearchReconcileResponse,
    val after: ArchiveSearchReconcileResponse,
    @field:Schema(description = "DB 기준으로 다시 색인한 문서 수")
    val reindexed: Int,
    @field:Schema(description = "고아라 삭제 표시로 바꾼 문서 수")
    val markedDeleted: Int,
    @field:Schema(description = "색인 버전이 더 높아 고치지 못한 수")
    val unresolved: Int,
    @field:Schema(description = "걸린 시간(밀리초)")
    val elapsedMs: Long,
)
