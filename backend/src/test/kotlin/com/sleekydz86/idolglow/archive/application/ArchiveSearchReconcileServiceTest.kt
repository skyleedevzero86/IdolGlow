package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

@DisplayName("아카이브 검색 색인 대조와 부분 복구")
class ArchiveSearchReconcileServiceTest {
    private val sourceReader = mockk<ArchiveSearchSourceReader>()
    private val indexPort = mockk<ArchiveSearchIndexPort>()
    private val audit = mockk<AdminAuditService>(relaxed = true)
    private val registry = SimpleMeterRegistry()

    private fun service(enabled: Boolean = true): ArchiveSearchReconcileService =
        ArchiveSearchReconcileService(
            sourceReader,
            indexPort,
            audit,
            SearchMetrics(registry),
            ArchiveSearchProperties(enabled = enabled),
        )

    @DisplayName("차이 난 문서는 같은 버전 덮어쓰기로 다시 색인하고 고아는 색인 버전 그대로 삭제 표시한다")
    @Test
    fun repairsDrift() {
        // given
        val missing = place(1, 2)
        every { sourceReader.all() } returns listOf(missing)
        every { indexPort.scan() } returnsMany
            listOf(listOf(orphan(9, 5)), listOf(entryOf(missing), orphan(9, 5).copy(deleted = true)))
        val stored = mutableListOf<ArchiveSearchDocument>()
        every { indexPort.index(capture(stored), true) } returns ArchiveSearchIndexOutcome.INDEXED

        // when
        val result = service().repair()

        // then
        val written = stored.map { it.documentId to it.deleted }
        assertEquals(listOf("GUIDE_PLACE-1" to false, "GUIDE_PLACE-9" to true), written)
        assertEquals(listOf(2L, 5L), stored.map { it.version })
        assertEquals(1 to 1, result.before.missing to result.before.orphan)
        assertEquals(0 to 0, result.after.missing to result.after.orphan)
        assertEquals(Triple(1, 1, 0), Triple(result.reindexed, result.markedDeleted, result.unresolved))
        verify(exactly = 1) { audit.log("ARCHIVE_SEARCH_REPAIR", "ARCHIVE_SEARCH", null, any()) }
    }

    @DisplayName("색인 버전이 더 높아 버려지면 해결 못 함으로 센다")
    @Test
    fun countsUnresolved() {
        // given
        val document = place(1, 2)
        every { sourceReader.all() } returns listOf(document)
        every { indexPort.scan() } returns listOf(entryOf(document).copy(version = 3))
        every { indexPort.index(any(), true) } returns ArchiveSearchIndexOutcome.STALE

        // when
        val result = service().repair()

        // then
        assertEquals(Triple(0, 0, 1), Triple(result.reindexed, result.markedDeleted, result.unresolved))
        assertEquals(1, result.after.versionMismatch)
    }

    @DisplayName("대조는 유형별 건수를 지표로 남기고 고치지 않는다")
    @Test
    fun reconcileRecordsMetrics() {
        // given
        every { sourceReader.all() } returns listOf(place(1, 1))
        every { indexPort.scan() } returns listOf(orphan(2, 1), orphan(3, 1))

        // when
        val result = service().reconcile()

        // then
        assertEquals(1 to 2, result.missing to result.orphan)
        assertEquals(listOf("GUIDE_PLACE-2", "GUIDE_PLACE-3"), result.samples.getValue("orphan"))
        assertEquals(2.0, gauge("orphan"))
        assertEquals(1.0, gauge("missing"))
        verify(exactly = 0) { indexPort.index(any(), any()) }
    }

    @DisplayName("검색이 꺼져 있으면 ARCHIVE_SEARCH_DISABLED 이고 엔진 오류는 ARCHIVE_SEARCH_FAILED 로 알린다")
    @Test
    fun reportsDisabledAndFailure() {
        // given
        every { sourceReader.all() } returns emptyList()
        every { indexPort.scan() } throws IllegalStateException("검색 엔진 연결 실패")

        // when
        val disabled = assertThrows<CustomException> { service(enabled = false).reconcile() }
        val failed = assertThrows<CustomException> { service().repair() }

        // then
        assertEquals(ArchiveExceptionType.SEARCH_DISABLED, disabled.getExceptionType())
        assertEquals(ArchiveExceptionType.SEARCH_FAILED, failed.getExceptionType())
        verify(exactly = 0) { audit.log(any(), any(), any(), any()) }
    }

    @DisplayName("주기 복구는 검색이 꺼져 있으면 돌지 않고 엔진 오류는 다음 주기로 넘긴다")
    @Test
    fun scheduledRepairSkipsAndSurvives() {
        // given
        every { sourceReader.all() } returns emptyList()
        every { indexPort.scan() } throws IllegalStateException("검색 엔진 연결 실패")

        // when
        service(enabled = false).repairScheduled()
        service().repairScheduled()

        // then
        verify(exactly = 1) { indexPort.scan() }
        verify(exactly = 0) { audit.log(any(), any(), any(), any()) }
    }

    private fun gauge(kind: String): Double? =
        registry.find(SearchMetrics.MISMATCH).tag("kind", kind).gauge()?.value()

    private fun place(
        id: Long,
        version: Long,
    ): ArchiveSearchDocument = ArchiveSearchDocument(ArchiveTargetType.GUIDE_PLACE, id, version, false, SNAPSHOT)

    private fun orphan(
        id: Long,
        version: Long,
    ): ArchiveIndexedEntry = ArchiveIndexedEntry(ArchiveTargetType.GUIDE_PLACE, id, version, false, "")

    private fun entryOf(document: ArchiveSearchDocument): ArchiveIndexedEntry =
        ArchiveIndexedEntry(document.targetType, document.targetId, document.version, false, document.translationHash)

    companion object {
        private val SNAPSHOT = ArchiveChangeSnapshot("성수 한우 구이", null, emptyList(), "travel", "mustEat", false)
    }
}
