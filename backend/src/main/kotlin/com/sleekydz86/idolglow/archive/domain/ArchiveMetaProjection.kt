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

@Entity
@Table(
    name = "archive_meta_projection",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_archive_meta_projection_target", columnNames = ["target_type", "target_id"]),
    ],
)
class ArchiveMetaProjection(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: ArchiveTargetType,
    @Column(name = "target_id", nullable = false)
    val targetId: Long,
    @Column(nullable = false)
    var version: Long,
    @Column(nullable = false)
    var deleted: Boolean,
    @Column(nullable = false, length = 200)
    var title: String,
    @Column(columnDefinition = "TEXT")
    var summary: String?,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var tags: List<String>,
    @Column(name = "archive_group", nullable = false, length = 20)
    var archiveGroup: String,
    @Column(name = "archive_sub_menu", length = 40)
    var archiveSubMenu: String?,
    @Column(name = "members_only", nullable = false)
    var membersOnly: Boolean,
    @Column(columnDefinition = "TEXT")
    var content: String? = null,
) : BaseEntity() {
    fun isNewerThanOrSame(received: Long): Boolean = version >= received

    fun apply(
        received: Long,
        snapshot: ArchiveChangeSnapshot,
    ) {
        version = received
        deleted = false
        title = snapshot.title
        summary = snapshot.summary
        tags = snapshot.tags
        archiveGroup = snapshot.group
        archiveSubMenu = snapshot.subMenu
        membersOnly = snapshot.membersOnly
    }

    fun applyPlace(
        place: ArchiveGuidePlace,
        placeContent: String,
    ) {
        apply(place.version, place.changeSnapshot())
        content = placeContent
    }

    fun holdsPlace(
        place: ArchiveGuidePlace,
        placeContent: String,
    ): Boolean =
        !deleted &&
            version == place.version &&
            title == place.name &&
            tags == place.tags &&
            archiveSubMenu == place.kind.name &&
            content == placeContent

    fun markDeleted(received: Long) {
        version = received
        deleted = true
    }

    companion object {
        fun from(
            targetType: ArchiveTargetType,
            targetId: Long,
            version: Long,
            snapshot: ArchiveChangeSnapshot,
        ): ArchiveMetaProjection =
            ArchiveMetaProjection(
                targetType = targetType,
                targetId = targetId,
                version = version,
                deleted = false,
                title = snapshot.title,
                summary = snapshot.summary,
                tags = snapshot.tags,
                archiveGroup = snapshot.group,
                archiveSubMenu = snapshot.subMenu,
                membersOnly = snapshot.membersOnly,
            )

        fun deletedMark(
            targetType: ArchiveTargetType,
            targetId: Long,
            version: Long,
        ): ArchiveMetaProjection =
            from(targetType, targetId, version, ArchiveChangeSnapshot()).apply { deleted = true }
    }
}
