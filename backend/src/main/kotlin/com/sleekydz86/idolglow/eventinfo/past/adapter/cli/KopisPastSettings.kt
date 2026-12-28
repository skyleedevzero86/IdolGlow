package com.sleekydz86.idolglow.eventinfo.past.adapter.cli

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisDailyUsage
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class KopisPastSettings private constructor(
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
    val dailyLimit: Int,
) {
    companion object {
        const val DATABASE_URL: String = "IDOLGLOW_KOPIS_PAST_DB_URL"
        const val DATABASE_USER: String = "IDOLGLOW_KOPIS_PAST_DB_USER"
        const val DATABASE_PASSWORD: String = "IDOLGLOW_KOPIS_PAST_DB_PASSWORD"
        const val SERVICE_KEY: String = "KOPIS_SERVICE_KEY"
        const val DAILY_LIMIT: String = "KOPIS_PAST_DAILY_LIMIT"
        private const val MASK: String = "***"
        const val DATABASE_NAME: String = "idolglow_kopis_past"

        fun from(
            env: Map<String, String>,
            allowedDatabase: String = DATABASE_NAME,
        ): KopisPastSettings {
            val url = env.required(DATABASE_URL)
            require(Regex("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/$allowedDatabase").matches(url)) {
                "$DATABASE_URL 은 이 PC 의 $allowedDatabase DB 주소여야 합니다. 다른 DB 에는 저장하지 않습니다."
            }
            return KopisPastSettings(
                databaseUrl = url,
                databaseUser = env.required(DATABASE_USER),
                databasePassword = env.requiredRaw(DATABASE_PASSWORD),
                dailyLimit = dailyLimitOf(env[DAILY_LIMIT]),
            )
        }

        fun serviceKeyOf(env: Map<String, String>): String = env.required(SERVICE_KEY)

        fun mask(
            env: Map<String, String>,
            text: String,
        ): String =
            listOfNotNull(env[SERVICE_KEY]?.trim(), env[DATABASE_PASSWORD])
                .filter { it.isNotBlank() }
                .flatMap { listOf(it, URLEncoder.encode(it, StandardCharsets.UTF_8)) }
                .fold(text) { masked, secret -> masked.replace(secret, MASK) }

        private fun dailyLimitOf(raw: String?): Int {
            if (raw.isNullOrBlank()) return KopisDailyUsage.MAX_CALLS
            val limit = requireNotNull(raw.trim().toIntOrNull()) { "$DAILY_LIMIT 은 숫자여야 합니다." }
            return KopisDailyUsage.requireLimit(limit)
        }

        private fun Map<String, String>.required(name: String): String = requiredRaw(name).trim()

        private fun Map<String, String>.requiredRaw(name: String): String =
            requireNotNull(this[name]?.takeIf { it.isNotBlank() }) { "환경 변수 $name 이 없습니다." }
    }
}
