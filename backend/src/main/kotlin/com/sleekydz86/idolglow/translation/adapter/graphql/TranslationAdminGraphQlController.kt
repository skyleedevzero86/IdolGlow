package com.sleekydz86.idolglow.translation.adapter.graphql

import com.sleekydz86.idolglow.translation.application.TranslationGlossaryService
import com.sleekydz86.idolglow.translation.application.TranslationSummaryPageService
import com.sleekydz86.idolglow.translation.application.dto.GlossaryPageResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationSummaryPageResult
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class TranslationAdminGraphQlController(
    private val summaryPageService: TranslationSummaryPageService,
    private val glossaryService: TranslationGlossaryService,
) {
    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminTranslationSummaryPage(
        @Argument type: String?,
        @Argument locale: String?,
        @Argument status: String?,
        @Argument sort: String?,
        @Argument page: Int?,
        @Argument size: Int?,
    ): TranslationSummaryPageResult =
        summaryPageService.page(
            type?.takeIf { it.isNotBlank() }?.let(TranslationContentType::parse),
            locale,
            status,
            sort,
            page ?: 0,
            size ?: DEFAULT_SIZE,
        )

    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminTranslationGlossaryPage(
        @Argument q: String?,
        @Argument locale: String?,
        @Argument mode: String?,
        @Argument sort: String?,
        @Argument page: Int?,
        @Argument size: Int?,
    ): GlossaryPageResult = glossaryService.page(q, locale, mode, sort, page ?: 0, size ?: DEFAULT_SIZE)

    companion object {
        private const val DEFAULT_SIZE = 20
    }
}
