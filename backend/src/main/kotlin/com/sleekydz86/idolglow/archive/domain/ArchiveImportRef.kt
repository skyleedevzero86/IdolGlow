package com.sleekydz86.idolglow.archive.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDateTime

@Entity
@Table(
    name = "archive_import_ref",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_archive_import_ref_source_key", columnNames = ["source_system", "source_key"]),
        UniqueConstraint(
            name = "uk_archive_import_ref_target",
            columnNames = ["source_system", "target_type", "target_id"],
        ),
    ],
)
class ArchiveImportRef(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "source_system", nullable = false, length = 40)
    val sourceSystem: String,
    @Column(name = "source_key", nullable = false, length = 120)
    val sourceKey: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    val targetType: ArchiveTargetType,
    @Column(name = "target_id", nullable = false)
    val targetId: Long,
    @Column(name = "source_hash", nullable = false, length = 64)
    val sourceHash: String,
    @Column(name = "created_by_import", nullable = false)
    val createdByImport: Boolean,
    @Column(name = "imported_version", nullable = false)
    val importedVersion: Long,
    @Column(name = "imported_at", nullable = false)
    val importedAt: LocalDateTime,
) {
    init {
        require(targetType in IMPORTABLE) { "이관 대상 종류가 아닙니다. targetType=$targetType" }
        require(sourceHash.length == HASH_LENGTH) { "원본 해시 길이가 맞지 않습니다. sourceKey=$sourceKey" }
    }

    companion object {
        private const val HASH_LENGTH = 64
        val IMPORTABLE: Set<ArchiveTargetType> = setOf(ArchiveTargetType.SCHOOL, ArchiveTargetType.GUIDE_PLACE)
    }
}

interface ArchiveImportRefRepository {
    fun save(ref: ArchiveImportRef): ArchiveImportRef

    fun findBySource(sourceSystem: String): List<ArchiveImportRef>

    fun delete(ref: ArchiveImportRef)
}
