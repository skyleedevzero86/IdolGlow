package com.sleekydz86.idolglow.idolglowissue.adapter.web

import com.sleekydz86.idolglow.idolglowissue.adapter.web.request.ArchiveClassificationRequest
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 아카이브", description = "기사의 아카이브 분류 관리 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/issues/{issueSlug}/articles/{articleSlug}/archive")
class AdminIdolGlowArchiveController(
    private val idolGlowArchiveClassificationService: IdolGlowArchiveClassificationService,
) {
    @Operation(summary = "기사의 아카이브 분류 정하기")
    @PutMapping
    fun classify(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
        @Valid @RequestBody request: ArchiveClassificationRequest,
    ): ResponseEntity<ArchiveClassificationResponse> {
        val command = ArchiveClassificationCommand(request.group, request.subMenu, request.membersOnly ?: false)
        return ResponseEntity.ok(idolGlowArchiveClassificationService.classify(issueSlug, articleSlug, command))
    }

    @Operation(summary = "기사를 아카이브에서 빼기")
    @DeleteMapping
    fun remove(
        @PathVariable issueSlug: String,
        @PathVariable articleSlug: String,
    ): ResponseEntity<Void> {
        idolGlowArchiveClassificationService.remove(issueSlug, articleSlug)
        return ResponseEntity.noContent().build()
    }
}
