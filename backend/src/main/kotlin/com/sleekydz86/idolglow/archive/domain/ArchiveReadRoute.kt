package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table

@Entity
@Table(name = "archive_read_route")
class ArchiveReadRoute(
    @Id
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val kind: ArchiveGuidePlaceKind,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var source: ArchiveReadSource = ArchiveReadSource.ORIGINAL,
    @Column(nullable = false)
    var version: Long = 0,
) : BaseEntity() {
    fun changeTo(next: ArchiveReadSource): Boolean {
        if (source == next) return false
        source = next
        version += 1
        return true
    }
}
