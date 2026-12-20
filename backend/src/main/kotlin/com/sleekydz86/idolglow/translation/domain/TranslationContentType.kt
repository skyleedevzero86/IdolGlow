package com.sleekydz86.idolglow.translation.domain

import java.util.Locale

enum class TranslationContentType(
    val official: Boolean,
    val fields: List<String>,
) {
    NOTICE(true, listOf("title", "introduction", "body")),
    EVENT(true, listOf("title", "introduction", "body")),
    PRODUCT(true, listOf("name", "description", "precautions")),
    ARTICLE(true, listOf("title", "kicker", "summary")),
    GUIDE_PLACE(true, listOf("name")),
    ARCHIVE_COURSE(true, ArchiveCourseFields.ALL),
    GLOW_COMMUNITY_POST(false, listOf("title", "content")),
    CONTENT_COMMENT(false, listOf("content")),
    PRODUCT_REVIEW(false, listOf("content")),
    COUPON(true, listOf("name", "guideText")),
    ;

    val privateInput: Boolean
        get() = this == PRODUCT_REVIEW

    companion object {
        private const val ECHO_LIMIT = 40

        fun parse(raw: String?): TranslationContentType {
            val normalized =
                raw
                    ?.trim()
                    ?.uppercase(Locale.ROOT)
                    ?.replace('-', '_')
                    .orEmpty()
            return entries.firstOrNull { it.name == normalized }
                ?: throw IllegalArgumentException("번역할 수 없는 콘텐츠 유형입니다: ${normalized.take(ECHO_LIMIT)}")
        }
    }
}

object ArchiveCourseFields {
    const val TIME: String = "time"
    const val PLACE: String = "place"
    const val SUPPLIES: String = "supplies"
    const val INTRO: String = "intro"
    private const val WEEK_LIMIT = 24
    private const val LIST_LIMIT = 20

    fun week(order: Int): String = "week.$order"

    fun caution(order: Int): String = "caution.$order"

    fun tip(order: Int): String = "tip.$order"

    fun question(order: Int): String = "faq.$order.q"

    fun answer(order: Int): String = "faq.$order.a"

    val ALL: List<String> =
        listOf(TIME, PLACE, SUPPLIES, INTRO) +
            (1..WEEK_LIMIT).map(::week) +
            (1..LIST_LIMIT).map(::caution) +
            (1..LIST_LIMIT).map(::tip) +
            (1..LIST_LIMIT).flatMap { listOf(question(it), answer(it)) }
}

enum class TranslationStatus {
    PENDING,
    VISIBLE,
    REVIEW,
    FAILED,
    SKIPPED,
}

enum class TranslationOrigin {
    MACHINE,
    MANUAL,
}

enum class GlossaryMode {
    FIXED,
    KEEP,
}

object TranslationLocales {
    const val KOREAN: String = "ko"
    const val ENGLISH: String = "en"
    const val ANY: String = "*"
    private const val LOCALE_ECHO = 8
    val TARGETS: List<String> = listOf(ENGLISH, "ja", "zh")

    fun servingOrder(requested: String): List<String> =
        if (requested == KOREAN) emptyList() else listOf(requested, ENGLISH).distinct().filter { it in TARGETS }

    fun requireTarget(raw: String): String {
        val locale = raw.trim().lowercase(Locale.ROOT)
        require(locale in TARGETS) { "번역 대상 언어가 아닙니다: ${locale.take(LOCALE_ECHO)}" }
        return locale
    }
}
