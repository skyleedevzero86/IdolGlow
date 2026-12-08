package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolPageResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSchoolResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller

@Controller
class ArchiveSchoolGraphQlController(
    private val archiveSchoolAdminService: ArchiveSchoolAdminService,
) {
    @QueryMapping
    fun archiveSchools(
        @Argument page: Int,
        @Argument size: Int,
    ): ArchiveSchoolPageResponse = archiveSchoolAdminService.findSchools(page, size)

    @QueryMapping
    fun archiveSchool(
        @Argument id: Long,
    ): ArchiveSchoolResponse = archiveSchoolAdminService.findSchool(id)
}
