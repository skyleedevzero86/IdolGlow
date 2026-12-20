package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.ForeignKey
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.io.Serializable
import java.time.LocalDateTime

@Embeddable
data class ArchivePlaceProductKey(
    @Column(name = "place_id", nullable = false)
    val placeId: Long = 0L,
    @Column(name = "product_id", nullable = false)
    val productId: Long = 0L,
) : Serializable {
    private companion object {
        private const val serialVersionUID: Long = 1L
    }
}

@Entity
@Table(
    name = "archive_place_products",
    indexes = [Index(name = "idx_archive_place_products_product", columnList = "product_id")],
)
class ArchivePlaceProductEntity(
    @EmbeddedId
    val key: ArchivePlaceProductKey,
    @Column(name = "display_order", nullable = false)
    val displayOrder: Int,
    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime,
) {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "place_id",
        insertable = false,
        updatable = false,
        foreignKey = ForeignKey(name = "fk_archive_place_products_place"),
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private val place: ArchiveGuidePlace? = null

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "product_id",
        insertable = false,
        updatable = false,
        foreignKey = ForeignKey(name = "fk_archive_place_products_product"),
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private val product: Product? = null
}
