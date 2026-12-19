package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import java.math.BigDecimal
import java.math.RoundingMode

data class ArchiveGuidePlaceInput(
    val kind: String?,
    val code: String?,
    val parentCode: String?,
    val category: String?,
    val name: String?,
    val price: Long?,
    val rating: BigDecimal?,
    val reviewCount: Int?,
    val latitude: BigDecimal?,
    val longitude: BigDecimal?,
    val imageUrls: List<String>?,
    val tags: List<String>?,
    val displayOrder: Int?,
    val status: String? = null,
) {
    fun toDraft(): ArchiveGuidePlaceDraft =
        ArchiveGuidePlaceDraft(
            kind = ArchiveGuidePlaceKind.parse(kind),
            code = ArchiveGuidePlaceRules.required(code).trim(),
            parentCode = parentCode?.trim()?.ifEmpty { null },
            category = category?.trim()?.ifEmpty { null },
            name = ArchiveGuidePlaceRules.required(name).trim(),
            figures =
                ArchiveGuidePlaceFigures(
                    price = ArchiveGuidePlaceRules.required(price),
                    rating = ArchiveGuidePlaceRules.required(rating),
                    reviewCount = ArchiveGuidePlaceRules.required(reviewCount),
                    displayOrder = ArchiveGuidePlaceRules.required(displayOrder),
                ),
            position = ArchiveGuidePlacePosition(latitude, longitude),
            imageUrls = ArchiveGuidePlaceRules.required(imageUrls),
            tags = ArchiveGuidePlaceRules.required(tags),
        )
}

data class ArchiveGuidePlaceFigures(
    val price: Long,
    val rating: BigDecimal,
    val reviewCount: Int,
    val displayOrder: Int,
) {
    init {
        ArchiveGuidePlaceRules.check(price in ArchiveGuidePlaceRules.MONEY_RANGE)
        ArchiveGuidePlaceRules.check(rating in ArchiveGuidePlaceRules.RATING_RANGE)
        ArchiveGuidePlaceRules.check(rating.stripTrailingZeros().scale() <= ArchiveGuidePlaceRules.RATING_SCALE)
        ArchiveGuidePlaceRules.check(reviewCount in ArchiveGuidePlaceRules.COUNT_RANGE)
        ArchiveGuidePlaceRules.check(displayOrder in ArchiveGuidePlaceRules.ORDER_RANGE)
    }

    fun storedRating(): BigDecimal = rating.setScale(ArchiveGuidePlaceRules.RATING_SCALE, RoundingMode.UNNECESSARY)
}

data class ArchiveGuidePlacePosition(
    val latitude: BigDecimal?,
    val longitude: BigDecimal?,
) {
    init {
        ArchiveGuidePlaceRules.check((latitude == null) == (longitude == null))
        latitude?.let { ArchiveGuidePlaceRules.checkCoordinate(it, ArchiveGuidePlaceRules.LATITUDE_RANGE) }
        longitude?.let { ArchiveGuidePlaceRules.checkCoordinate(it, ArchiveGuidePlaceRules.LONGITUDE_RANGE) }
    }

    fun storedLatitude(): BigDecimal? = latitude?.let(ArchiveGuidePlaceRules::storedCoordinate)

    fun storedLongitude(): BigDecimal? = longitude?.let(ArchiveGuidePlaceRules::storedCoordinate)
}

data class ArchiveGuidePlaceDraft(
    val kind: ArchiveGuidePlaceKind,
    val code: String,
    val parentCode: String?,
    val category: String?,
    val name: String,
    val figures: ArchiveGuidePlaceFigures,
    val position: ArchiveGuidePlacePosition,
    val imageUrls: List<String>,
    val tags: List<String>,
) {
    init {
        ArchiveGuidePlaceRules.check(ArchiveGuidePlaceRules.CODE_PATTERN.matches(code))
        ArchiveGuidePlaceRules.check((kind == ArchiveGuidePlaceKind.AREA_SPOT) == (parentCode != null))
        parentCode?.let { ArchiveGuidePlaceRules.check(ArchiveGuidePlaceRules.CODE_PATTERN.matches(it)) }
        ArchiveGuidePlaceRules.check(ArchiveGuidePlaceRules.isCategory(category.orEmpty()))
        ArchiveGuidePlaceRules.check(ArchiveGuidePlaceRules.codePoints(name) in 1..ArchiveGuidePlaceRules.NAME_MAX)
        ArchiveGuidePlaceRules.check(ArchiveGuidePlaceRules.isPlainText(name))
        ArchiveGuidePlaceRules.check(imageUrls.size <= ArchiveGuidePlaceRules.IMAGE_MAX)
        ArchiveGuidePlaceRules.check(imageUrls.all(ArchiveGuidePlaceRules::isImageUrl))
        ArchiveGuidePlaceRules.check(tags.size <= ArchiveGuidePlaceRules.TAG_MAX && tags.distinct().size == tags.size)
        ArchiveGuidePlaceRules.check(tags.all { ArchiveGuidePlaceRules.CODE_PATTERN.matches(it) })
    }
}

object ArchiveGuidePlaceRules {
    const val NAME_MAX = 120
    const val CATEGORY_MAX = 40
    const val IMAGE_MAX = 10
    const val IMAGE_URL_MAX = 500
    const val TAG_MAX = 20
    const val RATING_SCALE = 1
    private const val COORDINATE_SCALE = 6
    const val MONEY_MAX = 2_000_000_000L
    const val COUNT_MAX = 2_000_000_000
    const val ORDER_MAX = 100_000
    val CODE_PATTERN = Regex("[A-Za-z][A-Za-z0-9]{0,59}")
    val MONEY_RANGE: LongRange = 0L..MONEY_MAX
    val COUNT_RANGE: IntRange = 0..COUNT_MAX
    val ORDER_RANGE: IntRange = 0..ORDER_MAX
    val RATING_RANGE: ClosedRange<BigDecimal> = BigDecimal.ZERO..BigDecimal("5.0")
    val LATITUDE_RANGE: ClosedRange<BigDecimal> = BigDecimal("-90")..BigDecimal("90")
    val LONGITUDE_RANGE: ClosedRange<BigDecimal> = BigDecimal("-180")..BigDecimal("180")

    fun isImageUrl(value: String): Boolean = value.isNotBlank() && codePoints(value) <= IMAGE_URL_MAX

    fun wholeInt(
        value: BigDecimal?,
        max: Int,
    ): Int? = whole(value, max.toLong())?.toInt()

    fun isPlainText(value: String): Boolean = value.none(Char::isISOControl)

    fun whole(
        value: BigDecimal?,
        max: Long,
    ): Long? {
        if (value == null) return null
        check(value.stripTrailingZeros().scale() <= 0 && value >= BigDecimal.ZERO && value <= BigDecimal.valueOf(max))
        return value.longValueExact()
    }

    fun isCategory(value: String): Boolean = codePoints(value) <= CATEGORY_MAX && isPlainText(value)

    fun codePoints(value: String): Int = value.codePointCount(0, value.length)

    fun check(valid: Boolean) {
        if (!valid) throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)
    }

    fun <T : Any> required(value: T?): T = value ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)

    fun checkCoordinate(
        value: BigDecimal,
        range: ClosedRange<BigDecimal>,
    ) {
        check(value in range)
        check(value.stripTrailingZeros().scale() <= COORDINATE_SCALE)
    }

    fun storedCoordinate(value: BigDecimal): BigDecimal = value.setScale(COORDINATE_SCALE, RoundingMode.UNNECESSARY)
}
