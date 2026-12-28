package com.sleekydz86.idolglow.eventinfo.past.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate

@DisplayName("KOPIS 지난 공연 줄 읽기")
class KopisPastRowTest {
    private val row = KopisPastRow("PF1", "공연", "예술의전당", "2024.01.31", "2024.02.29", "연극", "서울특별시")

    @DisplayName("공연 번호가 없거나 공백뿐이면 저장할 수 없는 줄이다")
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["", " ", "\u00A0"])
    fun rejectsMissingId(id: String?) {
        // given
        val withoutId = row.copy(kopisId = id)

        // when
        val performance = withoutId.toPerformance()

        // then
        assertNull(performance)
    }

    @DisplayName("제목이 없거나 공백뿐이면 저장할 수 없는 줄이다")
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["", " ", "\u00A0"])
    fun rejectsMissingTitle(title: String?) {
        // given
        val withoutTitle = row.copy(title = title)

        // when
        val performance = withoutTitle.toPerformance()

        // then
        assertNull(performance)
    }

    @DisplayName("날짜를 읽을 수 없으면 날짜만 비우고 나머지는 그대로 둔다")
    @ParameterizedTest
    @ValueSource(strings = ["2024.02.30", "미정", "2024.1.5"])
    fun keepsRowWithUnreadableDate(startDate: String) {
        // given
        val unreadable = row.copy(startDate = startDate)

        // when
        val performance = unreadable.toPerformance()

        // then
        assertEquals(
            KopisPastPerformance("PF1", "공연", "예술의전당", null, LocalDate.of(2024, 2, 29), "연극", "서울특별시"),
            performance,
        )
    }

    @DisplayName("한 칸만 달라도 내용 값이 달라지고 옆 칸으로 글자가 옮겨 가도 구별한다")
    @Test
    fun hashSeparatesFields() {
        // given
        val base = row.toPerformance()!!

        // when
        val others =
            listOf(
                base.copy(title = "공연2"),
                base.copy(venue = null),
                base.copy(startDate = null),
                base.copy(endDate = null),
                base.copy(genre = "뮤지컬"),
                base.copy(area = "부산광역시"),
                base.copy(title = "공연예", venue = "술의전당"),
            )

        // then
        assertEquals(base.contentHash, row.toPerformance()!!.contentHash)
        others.forEach { assertNotEquals(base.contentHash, it.contentHash) }
        assertEquals(others.size, others.map { it.contentHash }.distinct().size)
    }
}
