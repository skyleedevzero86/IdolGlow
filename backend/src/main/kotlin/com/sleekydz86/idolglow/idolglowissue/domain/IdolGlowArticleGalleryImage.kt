package com.sleekydz86.idolglow.idolglowissue.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity
@Table(
    name = "idolglow_article_gallery_images",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_idolglow_article_gallery_order", columnNames = ["article_id", "display_order"]),
    ],
)
class IdolGlowArticleGalleryImage(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    val article: IdolGlowArticle,
    @Column(name = "display_order", nullable = false)
    val displayOrder: Int,
    @Column(name = "image_url", nullable = false, length = 500)
    var imageUrl: String,
) : BaseEntity() {
    fun replaceImage(imageUrl: String) {
        this.imageUrl = imageUrl
    }
}
