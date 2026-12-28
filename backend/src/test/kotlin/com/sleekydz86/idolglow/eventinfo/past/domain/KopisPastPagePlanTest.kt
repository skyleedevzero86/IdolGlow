package com.sleekydz86.idolglow.eventinfo.past.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("KOPIS 지난 공연 한 쪽 나누기")
class KopisPastPagePlanTest {
    @DisplayName("새 공연, 그대로인 공연, 바뀐 공연, 저장 못 하는 줄을 나눠 센다")
    @Test
    fun separatesRows() {
        // given
        val same = row("PF1", "그대로")
        val saved = mapOf("PF1" to same.toPerformance()!!.contentHash, "PF2" to "옛 내용")
        val rows = listOf(same, row("PF2", "바뀜"), row("PF3", "새 공연"), row(null, "번호 없음"))

        // when
        val plan = KopisPastPagePlan.of(rows, saved)

        // then
        assertEquals(KopisPastCounts(received = 4, created = 1, existing = 2, changed = 1, rejected = 1), plan.counts)
        assertEquals(listOf("PF3"), plan.inserts.map { it.kopisId })
        assertEquals(listOf("PF2"), plan.updates.map { it.kopisId })
    }

    @DisplayName("같은 쪽에 같은 번호가 두 번 오면 한 번만 넣고 나중 내용을 남긴다")
    @Test
    fun keepsLatestOfSameId() {
        // given
        val rows = listOf(row("PF1", "처음"), row("PF1", "나중"))

        // when
        val plan = KopisPastPagePlan.of(rows, emptyMap())

        // then
        assertEquals(KopisPastCounts(received = 2, created = 1, existing = 1, changed = 1), plan.counts)
        assertEquals(listOf("나중"), plan.inserts.map { it.title })
        assertEquals(emptyList<KopisPastPerformance>(), plan.updates)
    }

    private fun row(
        id: String?,
        title: String,
    ): KopisPastRow = KopisPastRow(id, title, "공연장", "2024.01.01", "2024.01.31", "연극", "서울특별시")
}
