package com.sleekydz86.idolglow.archive.application.dto

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal

@Schema(description = "아카이브 안내 장소")
data class ArchiveGuidePlaceResponse(
    val id: Long,
    @field:Schema(description = "종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY")
    val kind: String,
    @field:Schema(description = "화면이 쓰는 고유 이름. 종류 안에서 하나뿐")
    val code: String,
    @field:Schema(description = "속한 지역의 고유 이름. AREA_SPOT 에만 있음")
    val parentCode: String?,
    val category: String?,
    val name: String,
    val price: Long,
    val rating: BigDecimal,
    val reviewCount: Int,
    val latitude: BigDecimal?,
    val longitude: BigDecimal?,
    val imageUrls: List<String>,
    val tags: List<String>,
    val displayOrder: Int,
    val version: Long,
    @field:Schema(description = "공개 상태. DRAFT, PUBLISHED, HIDDEN. 회원 화면에는 PUBLISHED 만 나옴")
    val contentStatus: String,
) {
    companion object {
        fun from(place: ArchiveGuidePlace): ArchiveGuidePlaceResponse =
            ArchiveGuidePlaceResponse(
                id = place.id,
                kind = place.kind.name,
                code = place.code,
                parentCode = place.parentCode,
                category = place.category,
                name = place.name,
                price = place.price,
                rating = place.rating,
                reviewCount = place.reviewCount,
                latitude = place.latitude,
                longitude = place.longitude,
                imageUrls = place.imageUrls,
                tags = place.tags,
                displayOrder = place.displayOrder,
                version = place.version,
                contentStatus = place.status.name,
            )
    }
}
