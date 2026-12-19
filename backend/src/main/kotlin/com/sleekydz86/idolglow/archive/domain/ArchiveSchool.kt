package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table
import java.time.LocalDate

@Entity
@Table(name = "archive_schools")
class ArchiveSchool(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(nullable = false, length = 120)
    var name: String,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var region: ArchiveSchoolRegion,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var course: ArchiveSchoolCourse,
    @Enumerated(EnumType.STRING)
    @Column(name = "class_time", nullable = false, length = 20)
    var classTime: ArchiveSchoolClassTime,
    @Column(nullable = false)
    var tuition: Long,
    @Column(name = "application_fee", nullable = false)
    var applicationFee: Long,
    @Column(name = "apply_starts_at", nullable = false)
    var applyStartsAt: LocalDate,
    @Column(name = "apply_ends_at", nullable = false)
    var applyEndsAt: LocalDate,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var perks: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var features: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var benefits: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(name = "image_urls", nullable = false, columnDefinition = "TEXT")
    var imageUrls: List<String>,
    @Column(nullable = false)
    var partner: Boolean,
    @Column(nullable = false, columnDefinition = "TEXT")
    var intro: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    var curriculum: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    var strengths: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    var cautions: String,
    @Column(nullable = false)
    var version: Long = 1,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: ArchiveContentStatus = ArchiveContentStatus.PUBLISHED,
    @OrderBy("startsAt ASC, id ASC")
    @OneToMany(mappedBy = "school", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    val terms: MutableList<ArchiveSchoolTerm> = mutableListOf(),
) : BaseEntity() {
    fun update(draft: ArchiveSchoolDraft): Boolean {
        if (sameAs(draft)) return false
        applyBasics(draft)
        applyDetails(draft)
        replaceTerms(draft.terms)
        version += 1
        return true
    }

    fun sameAs(draft: ArchiveSchoolDraft): Boolean = toDraft() == draft.copy(terms = draft.terms.sortedWith(TERM_ORDER))

    fun changeStatus(next: ArchiveContentStatus): Boolean {
        if (status == next) return false
        status = next
        version += 1
        return true
    }

    val published: Boolean
        get() = status == ArchiveContentStatus.PUBLISHED

    fun retire(): Long {
        version += 1
        return version
    }

    fun changeSnapshot(): ArchiveChangeSnapshot =
        ArchiveChangeSnapshot(
            title = name,
            group = SNAPSHOT_GROUP,
            subMenu = SNAPSHOT_SUB_MENU,
        )

    fun statusOn(today: LocalDate): ArchiveSchoolStatus =
        when {
            today.isBefore(applyStartsAt) -> ArchiveSchoolStatus.UPCOMING
            today.isAfter(applyEndsAt) -> ArchiveSchoolStatus.CLOSED
            else -> ArchiveSchoolStatus.OPEN
        }

    private fun toDraft(): ArchiveSchoolDraft =
        ArchiveSchoolDraft(
            name = name,
            region = region,
            course = course,
            classTime = classTime,
            tuition = tuition,
            applicationFee = applicationFee,
            applyStartsAt = applyStartsAt,
            applyEndsAt = applyEndsAt,
            terms = terms.map { it.toDraft() }.sortedWith(TERM_ORDER),
            options = ArchiveSchoolOptions(perks, features, benefits),
            imageUrls = imageUrls,
            partner = partner,
            texts = ArchiveSchoolTexts(intro, curriculum, strengths, cautions),
        )

    private fun applyBasics(draft: ArchiveSchoolDraft) {
        name = draft.name
        region = draft.region
        course = draft.course
        classTime = draft.classTime
        tuition = draft.tuition
        applicationFee = draft.applicationFee
        applyStartsAt = draft.applyStartsAt
        applyEndsAt = draft.applyEndsAt
    }

    private fun applyDetails(draft: ArchiveSchoolDraft) {
        perks = draft.options.perks
        features = draft.options.features
        benefits = draft.options.benefits
        imageUrls = draft.imageUrls
        partner = draft.partner
        intro = draft.texts.intro
        curriculum = draft.texts.curriculum
        strengths = draft.texts.strengths
        cautions = draft.texts.cautions
    }

    private fun replaceTerms(drafts: List<ArchiveSchoolTermDraft>) {
        terms.removeIf { term -> drafts.none(term::matches) }
        drafts.forEach { draft ->
            val existing = terms.firstOrNull { it.matches(draft) }
            if (existing != null) {
                existing.reschedule(draft)
            } else {
                terms += newTerm(draft)
            }
        }
    }

    private fun newTerm(draft: ArchiveSchoolTermDraft): ArchiveSchoolTerm =
        ArchiveSchoolTerm(
            school = this,
            year = draft.year,
            season = draft.season,
            startsAt = draft.startsAt,
            endsAt = draft.endsAt,
        )

    companion object {
        private const val SNAPSHOT_GROUP = "glow"
        private const val SNAPSHOT_SUB_MENU = "schoolList"
        private val TERM_ORDER: Comparator<ArchiveSchoolTermDraft> =
            compareBy<ArchiveSchoolTermDraft> { it.year }.thenBy { it.season }

        fun create(draft: ArchiveSchoolDraft): ArchiveSchool =
            ArchiveSchool(
                name = draft.name,
                region = draft.region,
                course = draft.course,
                classTime = draft.classTime,
                tuition = draft.tuition,
                applicationFee = draft.applicationFee,
                applyStartsAt = draft.applyStartsAt,
                applyEndsAt = draft.applyEndsAt,
                perks = draft.options.perks,
                features = draft.options.features,
                benefits = draft.options.benefits,
                imageUrls = draft.imageUrls,
                partner = draft.partner,
                intro = draft.texts.intro,
                curriculum = draft.texts.curriculum,
                strengths = draft.texts.strengths,
                cautions = draft.texts.cautions,
            ).apply { replaceTerms(draft.terms) }
    }
}
