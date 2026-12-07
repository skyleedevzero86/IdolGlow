package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.archive.infrastructure.ArchiveCourseFaqListConverter
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveStringListConverter
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

@Entity
@Table(name = "archive_course_details")
class ArchiveCourseDetail(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "article_id", nullable = false, unique = true)
    val articleId: Long,
    @Column(nullable = false)
    var fee: Long,
    @Column(nullable = false, length = 200)
    var capacity: String,
    @Column(name = "class_time", nullable = false, length = 200)
    var classTime: String,
    @Column(nullable = false, length = 200)
    var place: String,
    @Column(nullable = false, length = 200)
    var supplies: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    var intro: String,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var weeks: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var cautions: List<String>,
    @Convert(converter = ArchiveStringListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var tips: List<String>,
    @Convert(converter = ArchiveCourseFaqListConverter::class)
    @Column(nullable = false, columnDefinition = "TEXT")
    var faqs: List<ArchiveCourseFaq>,
) : BaseEntity() {
    fun update(draft: ArchiveCourseDraft): Boolean {
        if (toDraft() == draft) return false
        fee = draft.fee
        capacity = draft.place.capacity
        classTime = draft.place.classTime
        place = draft.place.place
        supplies = draft.place.supplies
        intro = draft.intro
        weeks = draft.weeks
        cautions = draft.cautions
        tips = draft.tips
        faqs = draft.faqs
        return true
    }

    fun toDraft(): ArchiveCourseDraft =
        ArchiveCourseDraft(
            fee = fee,
            place = ArchiveCoursePlace(capacity, classTime, place, supplies),
            intro = intro,
            weeks = weeks,
            cautions = cautions,
            tips = tips,
            faqs = faqs,
        )

    companion object {
        fun create(
            articleId: Long,
            draft: ArchiveCourseDraft,
        ): ArchiveCourseDetail =
            ArchiveCourseDetail(
                articleId = articleId,
                fee = draft.fee,
                capacity = draft.place.capacity,
                classTime = draft.place.classTime,
                place = draft.place.place,
                supplies = draft.place.supplies,
                intro = draft.intro,
                weeks = draft.weeks,
                cautions = draft.cautions,
                tips = draft.tips,
                faqs = draft.faqs,
            )
    }
}
