package com.sleekydz86.idolglow.translation.application

import com.sleekydz86.idolglow.translation.application.dto.TranslationSummaryPageResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationSummaryResult
import com.sleekydz86.idolglow.translation.application.port.out.ContentTranslationPort
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class TranslationSummaryPageService(
    private val contentTranslationPort: ContentTranslationPort,
) {
    @Transactional(readOnly = true)
    fun page(
        type: TranslationContentType?,
        locale: String?,
        status: String?,
        sort: String?,
        page: Int,
        size: Int,
    ): TranslationSummaryPageResult {
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, MAX_PAGE_SIZE)
        val localeFilter = locale.orEmpty().trim().lowercase()
        val statusFilter = status.orEmpty().trim().uppercase()
        val filtered =
            contentTranslationPort
                .summary()
                .map { TranslationSummaryResult(it.type, it.locale, it.status.name, it.count) }
                .filter { type == null || it.type == type }
                .filter { localeFilter.isEmpty() || it.locale == localeFilter }
                .filter { statusFilter.isEmpty() || it.status == statusFilter }
                .sortedWith(order(sort))
        val totalPages = (filtered.size + safeSize - 1) / safeSize
        return TranslationSummaryPageResult(
            items = filtered.drop(safePage * safeSize).take(safeSize),
            page = safePage,
            size = safeSize,
            totalElements = filtered.size.toLong(),
            totalPages = totalPages,
            hasNext = safePage + 1 < totalPages,
        )
    }

    private fun order(sort: String?): Comparator<TranslationSummaryResult> {
        val tie = compareBy<TranslationSummaryResult>({ it.type.name }, { it.locale }, { it.status })
        return when (sort?.trim()?.lowercase()) {
            "type" -> tie
            "count_asc" -> compareBy<TranslationSummaryResult> { it.count }.then(tie)
            else -> compareByDescending<TranslationSummaryResult> { it.count }.then(tie)
        }
    }

    companion object {
        private const val MAX_PAGE_SIZE = 100
    }
}
