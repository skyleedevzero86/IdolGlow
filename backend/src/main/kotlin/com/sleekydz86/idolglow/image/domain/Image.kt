package com.sleekydz86.idolglow.image.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

@Entity
@Table(name = "images")
class Image(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Enumerated(EnumType.STRING)
    @Column(name = "aggregate_type", nullable = false, length = 30)
    val aggregateType: ImageAggregateType,
    @Column(name = "aggregate_id", nullable = false)
    val aggregateId: Long,
    @Column(name = "original_filename", nullable = false, length = 255)
    val originalFilename: String,
    @Column(name = "unique_filename", nullable = false, length = 255)
    val uniqueFilename: String,
    @Column(name = "extension", nullable = false, length = 20)
    val extension: String,
    @Column(name = "file_size", nullable = false)
    val fileSize: Long,
    @Column(name = "url", nullable = false, length = 500)
    val url: String,
    @Column(name = "sort_order", nullable = false)
    var sortOrder: Int = 0,
) : BaseEntity() {
    fun changeSortOrder(targetSortOrder: Int): Image {
        require(targetSortOrder >= 0) { "정렬 순서는 0 이상이어야 합니다." }
        sortOrder = targetSortOrder
        return this
    }

    companion object {
        fun ofStored(
            aggregateType: ImageAggregateType,
            aggregateId: Long,
            originalFilename: String,
            storageKey: String,
            url: String,
            fileSize: Long,
            sortOrder: Int,
        ): Image {
            require(url.isNotBlank()) { "이미지 URL은 비어 있을 수 없습니다." }
            require(fileSize > 0) { "파일 크기는 0보다 커야 합니다." }
            return Image(
                aggregateType = aggregateType,
                aggregateId = aggregateId,
                originalFilename = originalFilename,
                uniqueFilename = storageKey,
                extension = storageKey.substringAfterLast('.', "").lowercase(),
                fileSize = fileSize,
                url = url,
                sortOrder = sortOrder,
            )
        }

    }
}
