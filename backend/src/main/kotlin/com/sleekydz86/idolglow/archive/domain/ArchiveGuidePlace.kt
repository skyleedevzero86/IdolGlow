package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal

@Entity
@Table(
    name = "archive_guide_places",
    uniqueConstraints = [UniqueConstraint(name = "uk_archive_guide_places_kind_code", columnNames = ["kind", "code"])],
)
class ArchiveGuidePlace(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val kind: ArchiveGuidePlaceKind,
    @Column(nullable = false, length = 60)
    val code: String,
    @Column(name = "parent_code", length = 60)
    var parentCode: String?,
    @Column(length = 40)
    var category: String?,
    @Column(nullable = false, length = 120)
    var name: String,
    @Column(nullable = false)
    var price: Long,
    @Column(nullable = false, precision = 2, scale = 1)
    var rating: BigDecimal,
    @Column(name = "review_count", nullable = false)
    var reviewCount: Int,
    @Column(precision = 9, scale = 6)
    var latitude: BigDecimal?,
    @Column(precision = 9, scale = 6)
    var longitude: BigDecimal?,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(name = "image_urls", nullable = false, columnDefinition = "TEXT")
    var imageUrls: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var tags: List<String>,
    @Column(name = "display_order", nullable = false)
    var displayOrder: Int,
    @Column(nullable = false)
    var version: Long = 1,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: ArchiveContentStatus = ArchiveContentStatus.PUBLISHED,
) : BaseEntity() {
    fun changeStatus(next: ArchiveContentStatus): Boolean {
        if (status == next) return false
        status = next
        version += 1
        return true
    }

    val published: Boolean
        get() = status == ArchiveContentStatus.PUBLISHED

    fun changeSnapshot(): ArchiveChangeSnapshot =
        ArchiveChangeSnapshot(title = name, tags = tags, group = SNAPSHOT_GROUP, subMenu = kind.name)

    fun update(draft: ArchiveGuidePlaceDraft) {
        ArchiveGuidePlaceRules.check(draft.kind == kind && draft.code == code)
        parentCode = draft.parentCode
        category = draft.category
        name = draft.name
        applyFigures(draft.figures)
        latitude = draft.position.storedLatitude()
        longitude = draft.position.storedLongitude()
        imageUrls = draft.imageUrls
        tags = draft.tags
        version += 1
    }

    private fun applyFigures(figures: ArchiveGuidePlaceFigures) {
        price = figures.price
        rating = figures.storedRating()
        reviewCount = figures.reviewCount
        displayOrder = figures.displayOrder
    }

    companion object {
        private const val SNAPSHOT_GROUP = "guide"

        fun create(
            draft: ArchiveGuidePlaceDraft,
            status: ArchiveContentStatus = ArchiveContentStatus.PUBLISHED,
        ): ArchiveGuidePlace =
            ArchiveGuidePlace(
                kind = draft.kind,
                code = draft.code,
                parentCode = draft.parentCode,
                category = draft.category,
                name = draft.name,
                price = draft.figures.price,
                rating = draft.figures.storedRating(),
                reviewCount = draft.figures.reviewCount,
                latitude = draft.position.storedLatitude(),
                longitude = draft.position.storedLongitude(),
                imageUrls = draft.imageUrls,
                tags = draft.tags,
                displayOrder = draft.figures.displayOrder,
                status = status,
            )
    }
}
