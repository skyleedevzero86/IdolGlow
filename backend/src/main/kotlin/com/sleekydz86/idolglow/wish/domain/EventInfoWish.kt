package com.sleekydz86.idolglow.wish.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

@Entity
@Table(
    name = "event_info_wishes",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_event_info_wishes_user_event", columnNames = ["user_id", "event_key"]),
    ],
)
class EventInfoWish(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @Column(name = "event_key", nullable = false, length = EVENT_KEY_MAX_LENGTH)
    val eventKey: String,
    @Column(name = "title", nullable = false, length = TITLE_MAX_LENGTH)
    val title: String,
    @Column(name = "image_url", length = IMAGE_URL_MAX_LENGTH)
    val imageUrl: String?,
    @Column(name = "starts_on")
    val startsOn: LocalDate?,
    @Column(name = "ends_on")
    val endsOn: LocalDate?,
) : BaseEntity() {
    fun isEnded(today: LocalDate): Boolean = isEventEnded(endsOn, today)

    companion object {
        const val EVENT_KEY_MAX_LENGTH = 200
        const val TITLE_MAX_LENGTH = 200
        const val IMAGE_URL_MAX_LENGTH = 500

        private val COMPACT_DATE: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

        fun eventKeyOf(
            source: String,
            contentId: String,
        ): String {
            val key = "${source.trim()}:${contentId.trim()}"
            require(source.isNotBlank() && contentId.isNotBlank()) { "공연 출처와 콘텐츠 ID 가 필요합니다." }
            require(key.codePointCount(0, key.length) <= EVENT_KEY_MAX_LENGTH) { "공연 키가 너무 깁니다." }
            return key
        }

        fun normalizeTitle(raw: String?): String {
            val title = raw?.trim().orEmpty()
            val length = title.codePointCount(0, title.length)
            if (length == 0 || length > TITLE_MAX_LENGTH) throw CustomException(WishExceptionType.TITLE_INVALID)
            return title
        }

        fun normalizeImageUrl(raw: String?): String? {
            val url = raw?.trim().orEmpty()
            val web = url.startsWith("http://") || url.startsWith("https://")
            return url.takeIf { web && it.length <= IMAGE_URL_MAX_LENGTH }
        }

        fun parseDate(raw: String?): LocalDate? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            return try {
                if (text.contains('-')) LocalDate.parse(text) else LocalDate.parse(text, COMPACT_DATE)
            } catch (_: DateTimeParseException) {
                null
            }
        }

        fun isEventEnded(
            endsOn: LocalDate?,
            today: LocalDate,
        ): Boolean = endsOn != null && endsOn.isBefore(today)
    }
}
