package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolPageResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ArchiveSchoolGraphQlController(
    private val archiveSchoolAdminService: ArchiveSchoolAdminService,
) {
    @QueryMapping
    fun archiveSchools(
        @Argument page: Int,
        @Argument size: Int,
    ): ArchiveSchoolPageResponse = archiveSchoolAdminService.findSchools(page, size, publishedOnly = true)

    @QueryMapping
    fun archiveSchool(
        @Argument id: Long,
    ): ArchiveSchoolResponse = archiveSchoolAdminService.findSchool(id, publishedOnly = true)

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun createArchiveSchool(
        @Argument input: ArchiveSchoolGraphQlInput,
    ): ArchiveSchoolResponse = archiveSchoolAdminService.createSchool(input.toInput())

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun updateArchiveSchool(
        @Argument id: Long,
        @Argument input: ArchiveSchoolGraphQlInput,
    ): ArchiveSchoolResponse = archiveSchoolAdminService.updateSchool(id, input.toInput())

    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    fun deleteArchiveSchool(
        @Argument id: Long,
    ): Boolean {
        archiveSchoolAdminService.deleteSchool(id)
        return true
    }
}
