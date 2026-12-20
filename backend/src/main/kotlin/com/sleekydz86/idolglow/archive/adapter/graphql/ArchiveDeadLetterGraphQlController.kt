package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterReprocessed
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterView
import com.sleekydz86.idolglow.global.infrastructure.stream.StreamBacklog
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class ArchiveDeadLetterGraphQlController(
    private val archiveDeadLetterService: ArchiveDeadLetterService,
) {
    @QueryMapping
    fun adminArchiveDeadLetters(
        @Argument pendingOnly: Boolean?,
    ): List<ArchiveDeadLetterView> = archiveDeadLetterService.list(pendingOnly ?: true)

    @QueryMapping
    fun adminArchiveStreamBacklog(): StreamBacklog = archiveDeadLetterService.backlog()

    @MutationMapping
    fun reprocessArchiveDeadLetter(
        @Argument id: Long,
    ): ArchiveDeadLetterReprocessed = archiveDeadLetterService.reprocess(id)
}
