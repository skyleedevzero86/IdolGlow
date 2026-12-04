package com.sleekydz86.idolglow.productpackage.wishcategory.domain

import java.util.Locale

data class WishCategoryDraft(
    val group: WishCategoryGroup,
    val filterType: WishCategoryFilterType,
    val nameKo: String,
    val nameEn: String?,
    val nameJa: String?,
    val nameZh: String?,
    val tags: List<String>,
    val sortOrder: Int,
    val iconUrl: String?,
) {
    val nameKey: String = nameKeyOf(nameKo)

    companion object {
        const val MAX_NAME_LENGTH = 30
        const val MAX_TAG_LENGTH = 50
        const val MAX_TAG_COUNT = 20
        const val MAX_ICON_LENGTH = 500
        private val SPACES = Regex("[\\s\\u00A0]+")

        @Suppress("LongParameterList")
        fun of(
            group: WishCategoryGroup,
            filterType: WishCategoryFilterType,
            nameKo: String?,
            nameEn: String?,
            nameJa: String?,
            nameZh: String?,
            tags: List<String>?,
            sortOrder: Int?,
            iconUrl: String?,
        ): WishCategoryDraft =
            WishCategoryDraft(
                group = group,
                filterType = filterType,
                nameKo = requiredName(nameKo),
                nameEn = optionalName("영어", nameEn),
                nameJa = optionalName("일본어", nameJa),
                nameZh = optionalName("중국어", nameZh),
                tags = tagsFor(filterType, tags),
                sortOrder = sortOrderOf(sortOrder),
                iconUrl = iconUrlOf(iconUrl),
            )

        fun normalizeSpaces(raw: String?): String = raw?.replace(SPACES, " ")?.trim().orEmpty()

        fun nameKeyOf(name: String): String = normalizeSpaces(name).lowercase(Locale.ROOT)

        fun codePointLength(text: String): Int = text.codePointCount(0, text.length)

        private fun requiredName(raw: String?): String {
            val name = normalizeSpaces(raw)
            require(name.isNotEmpty()) { "한국어 이름은 비울 수 없습니다." }
            require(codePointLength(name) <= MAX_NAME_LENGTH) {
                "한국어 이름은 ${MAX_NAME_LENGTH}자 이하여야 합니다. length=${codePointLength(name)}"
            }
            return name
        }

        private fun optionalName(
            label: String,
            raw: String?,
        ): String? {
            val name = normalizeSpaces(raw).ifEmpty { return null }
            require(codePointLength(name) <= MAX_NAME_LENGTH) {
                "$label 이름은 ${MAX_NAME_LENGTH}자 이하여야 합니다. length=${codePointLength(name)}"
            }
            return name
        }

        private fun tagsFor(
            filterType: WishCategoryFilterType,
            raw: List<String>?,
        ): List<String> {
            if (filterType != WishCategoryFilterType.TAG) return emptyList()
            val tags =
                raw
                    .orEmpty()
                    .map(::normalizeSpaces)
                    .filter { it.isNotEmpty() }
                    .distinct()
            require(tags.size in 1..MAX_TAG_COUNT) {
                "태그로 고르는 분류는 태그가 1개 이상 ${MAX_TAG_COUNT}개 이하여야 합니다. count=${tags.size}"
            }
            tags.forEach { tag ->
                require(codePointLength(tag) <= MAX_TAG_LENGTH) {
                    "태그는 ${MAX_TAG_LENGTH}자 이하여야 합니다. tag=$tag"
                }
            }
            return tags
        }

        private fun sortOrderOf(raw: Int?): Int {
            val order = raw ?: 0
            require(order >= 0) { "순서는 0 이상이어야 합니다. sortOrder=$order" }
            return order
        }

        private fun iconUrlOf(raw: String?): String? {
            val url = raw?.trim().orEmpty().ifEmpty { return null }
            require(url.length <= MAX_ICON_LENGTH) { "아이콘 주소는 ${MAX_ICON_LENGTH}자 이하여야 합니다." }
            require((url.startsWith("/") && !url.startsWith("//")) || url.startsWith("https://")) {
                "아이콘 주소는 / 로 시작하는 사이트 경로 또는 https 주소여야 합니다."
            }
            return url
        }
    }
}
