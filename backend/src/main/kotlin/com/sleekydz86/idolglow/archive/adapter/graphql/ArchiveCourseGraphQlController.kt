package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.adapter.web.request.ArchiveCourseRequest
import com.sleekydz86.idolglow.archive.application.ArchiveCourseAdminService
import com.sleekydz86.idolglow.archive.application.ArchiveCourseQueryService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveCourseResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveCourseGraphQlController(
    private val archiveCourseQueryService: ArchiveCourseQueryService,
    private val archiveCourseAdminService: ArchiveCourseAdminService,
) {
    @QueryMapping
    fun archiveCourse(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
    ): ArchiveCourseResponse = archiveCourseQueryService.findPublishedCourse(issueSlug, articleSlug)

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminArchiveCourse(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
    ): ArchiveCourseResponse = archiveCourseAdminService.findCourse(issueSlug, articleSlug)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun putArchiveCourse(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
        @Argument input: ArchiveCourseRequest,
    ): ArchiveCourseResponse = archiveCourseAdminService.putCourse(issueSlug, articleSlug, input.toDraft())

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun removeArchiveCourse(
        @Argument issueSlug: String,
        @Argument articleSlug: String,
    ): Boolean {
        archiveCourseAdminService.removeCourse(issueSlug, articleSlug)
        return true
    }
}
