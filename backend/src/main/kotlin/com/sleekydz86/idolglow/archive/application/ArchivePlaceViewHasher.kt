package com.sleekydz86.idolglow.archive.application

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Component
class ArchivePlaceViewHasher(
    private val properties: ArchivePlaceViewProperties,
) {
    init {
        if (decode(properties.hmacKey) == null) {
            log.warn("장소 열람 기록 HMAC 키가 없거나 32바이트보다 짧아 열람을 세지 않습니다 key=app.archive.place-view.hmac-key")
        }
    }

    fun visitorHash(
        date: LocalDate,
        material: String,
        placeId: Long,
        locale: String,
    ): String? = dailyKey(date)?.let { hex(hmac(it, "$material|$placeId|$locale")) }

    fun addressToken(
        date: LocalDate,
        address: String,
    ): String? = dailyKey(date)?.let { hex(hmac(it, "$RATE_PURPOSE|$address")) }

    fun isReady(date: LocalDate): Boolean = baseKey(date) != null

    private fun dailyKey(date: LocalDate): ByteArray? = baseKey(date)?.let { hmac(it, "$PURPOSE|$date") }

    private fun baseKey(date: LocalDate): ByteArray? {
        val from = properties.nextHmacKeyFrom
        val raw = if (from != null && !date.isBefore(from)) properties.nextHmacKey else properties.hmacKey
        return decode(raw)
    }

    private fun decode(raw: String): ByteArray? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { Base64.getDecoder().decode(trimmed) }.getOrNull()?.takeIf { it.size >= MIN_KEY_BYTES }
    }

    private fun hmac(
        key: ByteArray,
        message: String,
    ): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(key, ALGORITHM))
        return mac.doFinal(message.toByteArray(StandardCharsets.UTF_8))
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private companion object {
        const val ALGORITHM = "HmacSHA256"
        const val PURPOSE = "archive-place-view"
        const val RATE_PURPOSE = "archive-place-view-rate"
        const val MIN_KEY_BYTES = 32
        val log = LoggerFactory.getLogger(ArchivePlaceViewHasher::class.java)
    }
}
