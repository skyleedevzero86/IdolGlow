package com.sleekydz86.idolglow.archive.domain

import java.math.BigDecimal
import java.security.MessageDigest

data class ArchiveImportBundle(
    val source: String = "",
    val schools: List<ArchiveImportSchoolRow> = emptyList(),
    val places: List<ArchiveImportPlaceRow> = emptyList(),
    val templates: List<ArchiveImportTemplateRow> = emptyList(),
) {
    fun sourceKeys(): List<String> =
        schools.map { it.sourceKey } + places.map { it.sourceKey } + templates.map { it.sourceKey }

    fun hasDuplicateKeys(): Boolean = sourceKeys().let { it.size != it.toSet().size }
}

data class ArchiveImportSchoolRow(
    val sourceKey: String,
    val school: ArchiveSchoolInput,
)

data class ArchiveImportPlaceRow(
    val sourceKey: String,
    val kind: String,
    val code: String,
    val parentCode: String? = null,
    val fields: ArchiveImportPlaceFields = ArchiveImportPlaceFields(),
)

data class ArchiveImportPlaceFields(
    val category: String? = null,
    val price: Long? = null,
    val rating: BigDecimal? = null,
    val reviewCount: Int? = null,
    val latitude: BigDecimal? = null,
    val longitude: BigDecimal? = null,
    val imageUrls: List<String>? = null,
    val tags: List<String>? = null,
) {
    fun differencesFrom(place: ArchiveGuidePlace): List<String> =
        listOfNotNull(
            "category".takeIf { category != null && category != place.category },
            "price".takeIf { price != null && price != place.price },
            "rating".takeIf { rating != null && rating.compareTo(place.rating) != 0 },
            "reviewCount".takeIf { reviewCount != null && reviewCount != place.reviewCount },
            "latitude".takeIf { latitude != null && !sameNumber(latitude, place.latitude) },
            "longitude".takeIf { longitude != null && !sameNumber(longitude, place.longitude) },
            "imageUrls".takeIf { imageUrls != null && imageUrls != place.imageUrls },
            "tags".takeIf { tags != null && tags != place.tags },
        )

    private fun sameNumber(
        expected: BigDecimal,
        actual: BigDecimal?,
    ): Boolean = actual != null && expected.compareTo(actual) == 0
}

data class ArchiveImportTemplateRow(
    val sourceKey: String,
    val group: String = "",
    val subMenu: String? = null,
    val title: String = "",
    val reason: String = "",
)

data class ArchiveImportBundleFile(
    val bundle: ArchiveImportBundle,
    val hash: String,
)

interface ArchiveImportBundleSource {
    fun load(): ArchiveImportBundleFile
}

enum class ArchiveImportVerdict {
    NEW,
    SAME,
    DIFFERENT,
    MISSING,
    INVALID,
    EXCLUDED,
}

object ArchiveImportHash {
    const val LEGACY_SOURCE: String = "LEGACY_SCREEN_V1"

    fun of(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
