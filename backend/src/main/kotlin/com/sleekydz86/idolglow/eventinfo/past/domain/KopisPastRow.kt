package com.sleekydz86.idolglow.eventinfo.past.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class KopisPastRow(
    val kopisId: String?,
    val title: String?,
    val venue: String?,
    val startDate: String?,
    val endDate: String?,
    val genre: String?,
    val area: String?,
) {
    fun toPerformance(): KopisPastPerformance? {
        val id = kopisId.orNullIfBlank()
        val name = title.orNullIfBlank()
        if (id == null || name == null) return null
        return KopisPastPerformance(
            kopisId = id,
            title = name,
            venue = venue.orNullIfBlank(),
            startDate = startDate.toDateOrNull(),
            endDate = endDate.toDateOrNull(),
            genre = genre.orNullIfBlank(),
            area = area.orNullIfBlank(),
        )
    }
}

data class KopisPastPerformance(
    val kopisId: String,
    val title: String,
    val venue: String?,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val genre: String?,
    val area: String?,
) {
    val contentHash: String
        get() {
            val fields = listOf(title, venue, startDate?.toString(), endDate?.toString(), genre, area)
            val source = fields.joinToString("") { field -> field?.let { "${it.length}:$it" } ?: "-" }
            val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
}

private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun String?.toDateOrNull(): LocalDate? {
    val digits = orNullIfBlank()?.replace(".", "")?.replace("-", "") ?: return null
    return runCatching { LocalDate.parse(digits, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
}
