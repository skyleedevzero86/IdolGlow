package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchTranslationPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

@DisplayName("아카이브 검색 색인 처리기")
class ArchiveSearchIndexServiceTest {
    private val port = mockk<ArchiveSearchIndexPort>()

    private val translations = mockk<ArchiveSearchTranslationPort>(relaxed = true)

    private val service = ArchiveSearchIndexService(port, translations)

    private val indexed = slot<ArchiveSearchDocument>()

    @DisplayName("등록 변경은 내용과 버전을 담은 문서로 색인하고 같은 버전을 덮어쓰지 않는다")
    @Test
    fun indexesCreatedChange() {
        // given
        every { port.index(capture(indexed), false) } returns ArchiveSearchIndexOutcome.INDEXED

        // when
        val result = service.handle(message("CREATED", SNAPSHOT, version = 3))

        // then
        assertEquals(EventMetaApplyResult.APPLIED, result)
        assertEquals(ArchiveSearchDocument(ArchiveTargetType.SCHOOL, 7, 3, false, SNAPSHOT), indexed.captured)
        assertEquals("SCHOOL-7", indexed.captured.documentId)
    }

    @DisplayName("안내 장소 변경은 장소 문서로 색인하고 숨김으로 생긴 삭제는 삭제 표시로 색인한다")
    @Test
    fun indexesGuidePlaceChange() {
        // given
        every { port.index(capture(indexed), false) } returns ArchiveSearchIndexOutcome.INDEXED
        val created = message("CREATED", SNAPSHOT, version = 1).copy(targetType = "GUIDE_PLACE")
        val deleted = message("DELETED", null, version = 2).copy(targetType = "GUIDE_PLACE")

        // when
        val createdResult = service.handle(created)
        val createdDocument = indexed.captured
        val deletedResult = service.handle(deleted)

        // then
        assertEquals(EventMetaApplyResult.APPLIED, createdResult)
        assertEquals("GUIDE_PLACE-7", createdDocument.documentId)
        assertEquals(EventMetaApplyResult.APPLIED, deletedResult)
        assertEquals(true, indexed.captured.deleted)
        assertEquals(null, indexed.captured.snapshot)
    }

    @DisplayName("장소 변경은 그 장소의 공개 번역을 함께 색인하고 삭제 표시에는 번역을 읽지 않는다")
    @Test
    fun attachesVisibleTranslations() {
        // given
        val japanese = mapOf("ja" to ArchiveSearchTranslation("聖水 韓牛グリル", null))
        every { translations.visibleFor(ArchiveTargetType.GUIDE_PLACE, listOf(7L)) } returns mapOf(7L to japanese)
        every { port.index(capture(indexed), false) } returns ArchiveSearchIndexOutcome.INDEXED

        // when
        service.handle(message("UPDATED", SNAPSHOT, version = 5).copy(targetType = "GUIDE_PLACE"))
        val updated = indexed.captured
        service.handle(message("DELETED", null, version = 6).copy(targetType = "GUIDE_PLACE"))

        // then
        assertEquals(japanese, updated.translations)
        assertEquals(emptyMap<String, ArchiveSearchTranslation>(), indexed.captured.translations)
        verify(exactly = 1) { translations.visibleFor(any(), any()) }
    }

    @DisplayName("삭제 변경은 내용이 없는 삭제 표시 문서로 색인한다")
    @Test
    fun indexesDeletionMark() {
        // given
        every { port.index(capture(indexed), false) } returns ArchiveSearchIndexOutcome.INDEXED

        // when
        service.handle(message("DELETED", SNAPSHOT, version = 4))

        // then
        assertEquals(ArchiveSearchDocument(ArchiveTargetType.SCHOOL, 7, 4, true, null), indexed.captured)
    }

    @DisplayName("검색 엔진이 낮은 버전이라 거절하면 STALE 이다")
    @Test
    fun reportsStale() {
        // given
        every { port.index(any(), false) } returns ArchiveSearchIndexOutcome.STALE

        // when
        val result = service.handle(message("UPDATED", SNAPSHOT, version = 1))

        // then
        assertEquals(EventMetaApplyResult.STALE, result)
    }

    @DisplayName("내용이 없는 수정은 오류이고 색인하지 않는다")
    @Test
    fun rejectsUpdateWithoutSnapshot() {
        // given
        val message = message("UPDATED", null, version = 2)

        // when
        val thrown = assertThrows<IllegalArgumentException> { service.handle(message) }

        // then
        assertEquals("아카이브 변경에 내용이 없습니다. eventId=event-1", thrown.message)
        verify(exactly = 0) { port.index(any(), any()) }
    }

    @DisplayName("변경 종류를 모르는 변경은 오류이고 색인하지 않는다")
    @Test
    fun rejectsUnknownChangeType() {
        // given
        val message = message("RENAMED", SNAPSHOT, version = 2)

        // when
        assertThrows<IllegalArgumentException> { service.handle(message) }

        // then
        verify(exactly = 0) { port.index(any(), any()) }
    }

    private fun message(
        changeType: String,
        snapshot: ArchiveChangeSnapshot?,
        version: Long,
    ): ArchiveChangeMessage =
        ArchiveChangeMessage(
            eventId = "event-1",
            changeType = changeType,
            targetType = "SCHOOL",
            targetId = 7,
            version = version,
            occurredAt = "2026-12-09T02:00:00+09:00",
            snapshot = snapshot,
        )

    companion object {
        private val SNAPSHOT =
            ArchiveChangeSnapshot("한빛예술학교 😀 日本語 中文", "요약", listOf("학교"), "glow", "schoolList", false)
    }
}
