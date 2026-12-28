package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail

object KopisPastErrorText {
    private const val MASK: String = "***"
    private val CONTROL = Regex("[\\p{Cntrl}\\s]+")
    private val ADDRESS = Regex("(?i)\\b[a-z][a-z0-9+.-]*://\\S+")
    private val BEARER = Regex("(?i)\\bbearer\\s+\\S+")
    private val SECRET_PAIR =
        Regex("(?i)([\\w-]*(?:service|key|token|secret|password|authorization|cookie)[\\w-]*)\\s*[=:]\\s*\\S+")
    private val LONG_TOKEN = Regex("[A-Za-z0-9+/_%=.-]{20,}")

    fun safe(
        raw: String,
        mask: (String) -> String,
    ): String {
        val masked =
            mask(raw)
                .replace(CONTROL, " ")
                .replace(ADDRESS, "[주소 가림]")
                .replace(BEARER, MASK)
                .replace(SECRET_PAIR, "$1=$MASK")
                .replace(LONG_TOKEN, MASK)
                .trim()
        return KopisPastErrorDetail.cut(masked)
    }
}
