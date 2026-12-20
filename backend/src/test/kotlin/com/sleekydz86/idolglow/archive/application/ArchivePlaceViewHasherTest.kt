package com.sleekydz86.idolglow.archive.application

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Base64

@DisplayName("장소 열람 기록 날짜별 HMAC 계산")
class ArchivePlaceViewHasherTest {
    private val day = LocalDate.of(2026, 12, 20)

    @DisplayName("같은 키를 받은 서버는 같은 날 같은 값을 내고 날짜나 키가 바뀌면 값이 바뀐다")
    @Test
    fun sameKeySameDaySameValue() {
        // given
        val key = randomKey()
        val first = ArchivePlaceViewHasher(properties(key))
        val second = ArchivePlaceViewHasher(properties(key))
        val otherKey = ArchivePlaceViewHasher(properties(randomKey()))

        // when
        val today = first.visitorHash(day, "ip:203.0.113.7", 1, "ko")

        // then
        assertEquals(today, second.visitorHash(day, "ip:203.0.113.7", 1, "ko"))
        assertNotEquals(today, first.visitorHash(day.plusDays(1), "ip:203.0.113.7", 1, "ko"))
        assertNotEquals(today, otherKey.visitorHash(day, "ip:203.0.113.7", 1, "ko"))
        assertNotEquals(today, first.addressToken(day, "203.0.113.7"))
    }

    @DisplayName("키가 비었거나 Base64 가 아니거나 32바이트보다 짧으면 값을 만들지 않는다")
    @Test
    fun rejectsMissingOrShortKey() {
        // given
        val keys = listOf("", "   ", "not base64 !!", Base64.getEncoder().encodeToString(ByteArray(31)))

        // when
        val results = keys.map { ArchivePlaceViewHasher(properties(it)).visitorHash(day, "ip:1", 1, "ko") }

        // then
        results.forEach { assertNull(it) }
        assertEquals(
            64,
            ArchivePlaceViewHasher(properties(Base64.getEncoder().encodeToString(ByteArray(32))))
                .visitorHash(day, "ip:1", 1, "ko")!!
                .length,
        )
    }

    @DisplayName("다음 키는 시작 날짜 전에는 쓰지 않고 시작 날짜부터 쓴다")
    @Test
    fun nextKeyFromStartDate() {
        // given
        val current = randomKey()
        val next = randomKey()
        val rotating =
            ArchivePlaceViewHasher(
                properties(current).apply {
                    nextHmacKey = next
                    nextHmacKeyFrom = day.plusDays(1)
                },
            )

        // when
        val before = rotating.visitorHash(day, "vid:a", 1, "en")
        val from = rotating.visitorHash(day.plusDays(1), "vid:a", 1, "en")

        // then
        assertEquals(ArchivePlaceViewHasher(properties(current)).visitorHash(day, "vid:a", 1, "en"), before)
        assertEquals(ArchivePlaceViewHasher(properties(next)).visitorHash(day.plusDays(1), "vid:a", 1, "en"), from)
    }

    private fun properties(key: String): ArchivePlaceViewProperties =
        ArchivePlaceViewProperties().apply { hmacKey = key }

    private fun randomKey(): String =
        Base64.getEncoder().encodeToString(ByteArray(48).also { SecureRandom().nextBytes(it) })
}
