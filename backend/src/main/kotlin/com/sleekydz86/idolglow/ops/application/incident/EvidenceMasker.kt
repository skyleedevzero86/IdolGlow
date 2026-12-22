package com.sleekydz86.idolglow.ops.application.incident

import org.springframework.stereotype.Component

@Component
class EvidenceMasker {
    fun mask(raw: String?): String? {
        val text = raw?.lineSequence()?.firstOrNull()?.trim()?.ifEmpty { null } ?: return null
        val masked = PATTERNS.fold(text) { acc, pattern -> pattern.replace(acc, MASK) }
        return masked.takeIf(::isClean)?.truncateCodePoints(LINE_MAX)
    }

    fun isClean(text: String): Boolean = PATTERNS.none { pattern -> pattern.findAll(text).any { it.value != MASK } }

    private fun String.truncateCodePoints(max: Int): String =
        if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))

    companion object {
        const val MASK: String = "[가림]"
        const val LINE_MAX: Int = 200
        private val PATTERNS: List<Regex> =
            listOf(
                Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
                Regex("(?i)bearer\\s+[^\\s,;]+"),
                Regex("(?i)(token|password|secret|key)\\s*[=:]\\s*[^\\s,;&]+"),
                Regex("\\?[^\\s]+"),
                Regex("(?<![0-9])[0-9][0-9-]{7,}[0-9](?![0-9])"),
                Regex("[A-Za-z0-9_-]{32,}"),
            )
    }
}
