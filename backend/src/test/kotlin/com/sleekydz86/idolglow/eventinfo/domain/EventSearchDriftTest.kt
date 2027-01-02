package com.sleekydz86.idolglow.eventinfo.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("공연 DB 와 검색 색인의 차이")
class EventSearchDriftTest {
    @DisplayName("누락과 버전과 내용과 고아를 나누어 세고 같은 공연은 세지 않는다")
    @Test
    fun classifiesDifferences() {
        // given
        val expected = listOf(document("same"), document("missing"), document("version", 3), document("content"))
        val indexed =
            listOf(
                document("same"),
                document("version", 2),
                document("content").copy(titles = mapOf("en" to "Old")),
                document("orphan"),
            )

        // when
        val drift = EventSearchDrift.between(expected, indexed)

        // then
        assertEquals(listOf("missing"), drift.missing.map { it.globalId })
        assertEquals(listOf("version"), drift.versionMismatch.map { it.globalId })
        assertEquals(listOf("content"), drift.contentMismatch.map { it.globalId })
        assertEquals(listOf("orphan"), drift.orphans.map { it.globalId })
        assertEquals(4, drift.total)
    }

    @DisplayName("이미 삭제 표시한 고아는 다시 세지 않고, 병합된 공연은 DB 에 있으므로 고아가 아니다")
    @Test
    fun ignoresHiddenOrphanAndMerged() {
        // given
        val merged = document("merged").copy(status = "MERGED", mergedInto = "same")
        val hidden = document("gone").copy(status = EventSearchDocument.DELETED)

        // when
        val drift = EventSearchDrift.between(listOf(merged), listOf(merged, hidden))

        // then
        assertEquals(0 to 0, drift.total to drift.indexedActive)
    }

    private fun document(
        globalId: String,
        version: Long = 1,
    ): EventSearchDocument =
        EventSearchDocument(globalId, "공연", emptyMap(), "세종문화회관", null, null, "ACTIVE", null, version)
}
