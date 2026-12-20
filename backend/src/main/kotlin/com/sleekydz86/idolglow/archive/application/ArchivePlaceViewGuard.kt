package com.sleekydz86.idolglow.archive.application

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

@Component
class ArchivePlaceViewGuard {
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile private var day: LocalDate = LocalDate.MIN

    internal var maxEntries: Int = DEFAULT_MAX_ENTRIES

    fun firstToday(
        visitorKey: String,
        placeId: Long,
        locale: String,
        today: LocalDate,
    ): Boolean {
        resetIfNewDay(today)
        if (seen.size >= maxEntries) {
            log.warn("장소 열람 중복 막기 메모리 한도에 닿아 기록하지 않음 size={}", seen.size)
            return false
        }
        return seen.add(hash("$visitorKey|$placeId|$locale|$today"))
    }

    private fun resetIfNewDay(today: LocalDate) {
        if (day == today) return
        synchronized(this) {
            if (day == today) return
            seen.clear()
            day = today
        }
    }

    private fun hash(value: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 200_000
        val log = LoggerFactory.getLogger(ArchivePlaceViewGuard::class.java)
    }
}
