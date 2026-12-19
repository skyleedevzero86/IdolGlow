package com.sleekydz86.idolglow.translation.adapter.web

import com.sleekydz86.idolglow.translation.application.TranslationGlossaryService
import com.sleekydz86.idolglow.translation.application.TranslationSummaryPageService
import com.sleekydz86.idolglow.translation.application.dto.GlossaryPageResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationSummaryPageResult
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 번역", description = "번역 현황·용어집 목록 페이지 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/admin/translations")
class AdminTranslationPageController(
    private val summaryPageService: TranslationSummaryPageService,
    private val glossaryService: TranslationGlossaryService,
) {
    @Operation(summary = "번역 현황 합계 목록 페이지 (유형·언어·상태 필터, 정렬)")
    @GetMapping("/summary/page")
    fun summaryPage(
        @RequestParam(required = false) type: String?,
        @RequestParam(required = false) locale: String?,
        @RequestParam(required = false) status: String?,
        @RequestParam(required = false) sort: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): ResponseEntity<TranslationSummaryPageResult> =
        ResponseEntity.ok(
            summaryPageService.page(
                type?.takeIf { it.isNotBlank() }?.let(TranslationContentType::parse),
                locale,
                status,
                sort,
                page,
                size,
            ),
        )

    @Operation(summary = "용어집 목록 페이지 (검색·언어·방식 필터, 정렬)")
    @GetMapping("/glossary/page")
    fun glossaryPage(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) locale: String?,
        @RequestParam(required = false) mode: String?,
        @RequestParam(required = false) sort: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): ResponseEntity<GlossaryPageResult> =
        ResponseEntity.ok(glossaryService.page(q, locale, mode, sort, page, size))
}
