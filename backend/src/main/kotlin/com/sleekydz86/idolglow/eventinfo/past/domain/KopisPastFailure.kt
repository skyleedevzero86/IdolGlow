package com.sleekydz86.idolglow.eventinfo.past.domain

import java.time.Instant
import java.time.YearMonth

enum class KopisPastErrorAnalysis {
    EXTRACTED,
    UNREADABLE,
    NO_RESPONSE,
    SAVE_FAILED,
}

data class KopisPastErrorDetail(
    val analysis: KopisPastErrorAnalysis,
    val message: String,
    val httpStatus: Int? = null,
    val errorCode: String? = null,
) {
    init {
        require(message.length <= MESSAGE_MAX) { "오류 메시지는 ${MESSAGE_MAX}자까지입니다. length=${message.length}" }
    }

    fun describe(): String =
        listOfNotNull(httpStatus?.let { "HTTP=$it" }, errorCode?.let { "KOPIS코드=$it" }, message).joinToString(" ")

    companion object {
        const val MESSAGE_MAX: Int = 500

        fun cut(text: String): String {
            val short = text.take(MESSAGE_MAX)
            return if (short.lastOrNull()?.isHighSurrogate() == true) short.dropLast(1) else short
        }
    }
}

data class KopisPastFailure(
    val occurredAt: Instant,
    val month: YearMonth,
    val page: Int,
    val lastSavedPage: Int,
    val detail: KopisPastErrorDetail,
)
