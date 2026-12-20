package com.sleekydz86.idolglow.archive.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("아카이브 DB 와 검색 색인 대조")
class ArchiveSearchDriftTest {
    @DisplayName("버전과 번역 지문이 같고 살아 있으면 차이가 없다")
    @Test
    fun noDriftWhenSame() {
        // given
        val document = place(1, version = 3, translations = EN)

        // when
        val drift = ArchiveSearchDrift.between(listOf(document), listOf(entryOf(document)))

        // then
        assertEquals(0, drift.total)
        assertEquals(1, drift.indexedLive)
    }

    @DisplayName("색인에 없거나 삭제 표시된 대상은 누락이다")
    @Test
    fun missingWhenAbsentOrDeleted() {
        // given
        val absent = place(1)
        val tombstoned = place(2, version = 4)

        // when
        val drift =
            ArchiveSearchDrift.between(listOf(absent, tombstoned), listOf(entryOf(tombstoned).copy(deleted = true)))

        // then
        assertEquals(listOf(1L, 2L), drift.missing.map { it.targetId })
        assertEquals(2, drift.total)
    }

    @DisplayName("색인 버전이 DB 버전과 다르면 버전 불일치다")
    @Test
    fun versionMismatch() {
        // given
        val document = place(1, version = 5)

        // when
        val drift = ArchiveSearchDrift.between(listOf(document), listOf(entryOf(document).copy(version = 4)))

        // then
        assertEquals(listOf(1L), drift.versionMismatch.map { it.targetId })
        assertEquals(1, drift.total)
    }

    @DisplayName("버전은 같고 공개 번역이 다르면 번역 불일치다")
    @Test
    fun translationMismatch() {
        // given
        val document = place(1, translations = EN)

        // when
        val drift = ArchiveSearchDrift.between(listOf(document), listOf(entryOf(place(1))))

        // then
        assertEquals(listOf(1L), drift.translationMismatch.map { it.targetId })
        assertEquals(1, drift.total)
    }

    @DisplayName("대상이 아닌데 색인에 살아 있으면 고아이고 이미 삭제 표시된 문서는 고아가 아니다")
    @Test
    fun orphanOnlyWhenLive() {
        // given
        val live = entryOf(place(7))
        val tombstone = entryOf(place(8)).copy(deleted = true)

        // when
        val drift = ArchiveSearchDrift.between(emptyList(), listOf(live, tombstone))

        // then
        assertEquals(listOf(7L), drift.orphans.map { it.targetId })
        assertEquals(1, drift.total)
    }

    @DisplayName("같은 번호라도 대상 종류가 다르면 다른 문서다")
    @Test
    fun keysIncludeTargetType() {
        // given
        val school = ArchiveSearchDocument(ArchiveTargetType.SCHOOL, 1, 1, false, SNAPSHOT)

        // when
        val drift = ArchiveSearchDrift.between(listOf(school), listOf(entryOf(place(1))))

        // then
        assertEquals(listOf(1L), drift.missing.map { it.targetId })
        assertEquals(listOf(ArchiveTargetType.GUIDE_PLACE), drift.orphans.map { it.targetType })
    }

    @DisplayName("번역 지문은 언어 순서에 상관없고 글자가 바뀌면 달라지며 번역이 없으면 빈 문자열이다")
    @Test
    fun translationHash() {
        // given
        val ja = ArchiveSearchTranslation("聖水 韓牛グリル", null)
        val en = ArchiveSearchTranslation("Seongsu Hanwoo Grill", null)

        // when
        val forward = ArchiveSearchTranslation.hashOf(linkedMapOf("en" to en, "ja" to ja))
        val backward = ArchiveSearchTranslation.hashOf(linkedMapOf("ja" to ja, "en" to en))
        val edited = en.copy(title = "Seongsu Hanwoo Grill!")
        val changed = ArchiveSearchTranslation.hashOf(mapOf("en" to edited, "ja" to ja))

        // then
        assertEquals(forward, backward)
        assertNotEquals(forward, changed)
        assertEquals(16, forward.length)
        assertEquals("", ArchiveSearchTranslation.hashOf(emptyMap()))
    }

    private fun place(
        id: Long,
        version: Long = 1,
        translations: Map<String, ArchiveSearchTranslation> = emptyMap(),
    ): ArchiveSearchDocument =
        ArchiveSearchDocument(ArchiveTargetType.GUIDE_PLACE, id, version, false, SNAPSHOT, translations)

    private fun entryOf(document: ArchiveSearchDocument): ArchiveIndexedEntry =
        ArchiveIndexedEntry(document.targetType, document.targetId, document.version, false, document.translationHash)

    companion object {
        private val SNAPSHOT = ArchiveChangeSnapshot("성수 한우 구이", null, emptyList(), "travel", "mustEat", false)
        private val EN = mapOf("en" to ArchiveSearchTranslation("Seongsu Hanwoo Grill", null))
    }
}
