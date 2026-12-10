package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDate

@Entity
@Table(
    name = "archive_school_terms",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_archive_school_terms_school_year_season",
            columnNames = ["school_id", "term_year", "season"],
        ),
    ],
)
class ArchiveSchoolTerm(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    val school: ArchiveSchool,
    @Column(name = "term_year", nullable = false)
    val year: Int,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val season: ArchiveSchoolSeason,
    @Column(name = "starts_at", nullable = false)
    var startsAt: LocalDate,
    @Column(name = "ends_at", nullable = false)
    var endsAt: LocalDate,
) : BaseEntity() {
    fun matches(draft: ArchiveSchoolTermDraft): Boolean = year == draft.year && season == draft.season

    fun reschedule(draft: ArchiveSchoolTermDraft) {
        startsAt = draft.startsAt
        endsAt = draft.endsAt
    }

    fun toDraft(): ArchiveSchoolTermDraft = ArchiveSchoolTermDraft(year, season, startsAt, endsAt)
}
