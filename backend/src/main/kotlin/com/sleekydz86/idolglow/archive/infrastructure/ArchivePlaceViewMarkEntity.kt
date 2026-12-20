package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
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
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.io.Serializable
import java.sql.Types
import java.time.LocalDate

@Embeddable
data class ArchivePlaceViewMarkKey(
    @Column(name = "view_date", nullable = false)
    val viewDate: LocalDate = LocalDate.MIN,
    @JdbcTypeCode(Types.CHAR)
    @Column(name = "visitor_hash", nullable = false, length = 64)
    val visitorHash: String = "",
    @Column(name = "place_id", nullable = false)
    val placeId: Long = 0L,
    @Column(nullable = false, length = 5)
    val locale: String = "",
) : Serializable {
    private companion object {
        private const val serialVersionUID: Long = 1L
    }
}

@Entity
@Table(
    name = "archive_place_view_marks",
    indexes = [Index(name = "idx_archive_place_view_marks_place", columnList = "place_id")],
)
class ArchivePlaceViewMarkEntity(
    @EmbeddedId
    val key: ArchivePlaceViewMarkKey,
) {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "place_id",
        insertable = false,
        updatable = false,
        foreignKey = ForeignKey(name = "fk_archive_place_view_marks_place"),
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private val place: ArchiveGuidePlace? = null
}
