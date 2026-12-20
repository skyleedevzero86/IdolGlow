package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReindexResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

@Service
class ArchiveSearchReindexService(
    private val archiveSearchSourceReader: ArchiveSearchSourceReader,
    private val archiveSearchIndexPort: ArchiveSearchIndexPort,
    private val adminAuditService: AdminAuditService,
    private val properties: ArchiveSearchProperties,
    private val searchMetrics: SearchMetrics,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun reindexAll(): ArchiveSearchReindexResponse {
        if (!properties.enabled) throw CustomException(ArchiveExceptionType.SEARCH_DISABLED)
        val started = Instant.now()
        val outcomes =
            try {
                indexEvery(archiveSearchSourceReader::articlesAfter) +
                    indexEvery(archiveSearchSourceReader::schoolsAfter) +
                    indexEvery(archiveSearchSourceReader::placesAfter)
            } catch (e: IllegalStateException) {
                log.warn("아카이브 검색 색인 다시 만들기 실패.", e)
                throw CustomException(ArchiveExceptionType.SEARCH_FAILED)
            }
        val result =
            ArchiveSearchReindexResponse(
                indexed = outcomes.count { it == ArchiveSearchIndexOutcome.INDEXED },
                stale = outcomes.count { it == ArchiveSearchIndexOutcome.STALE },
            )
        searchMetrics.reindexed("archive", "full", Duration.between(started, Instant.now()))
        adminAuditService.log(AUDIT_ACTION, AUDIT_TARGET, null, "indexed=${result.indexed} stale=${result.stale}")
        log.info("아카이브 검색 색인 다시 만들기 완료. indexed={} stale={}", result.indexed, result.stale)
        return result
    }

    private fun indexEvery(pageAfter: (Long, Int) -> List<ArchiveSearchDocument>): List<ArchiveSearchIndexOutcome> {
        val outcomes = mutableListOf<ArchiveSearchIndexOutcome>()
        var page = pageAfter(0, PAGE_SIZE)
        while (page.isNotEmpty()) {
            outcomes += page.map { archiveSearchIndexPort.index(it, overwriteSameVersion = true) }
            page = pageAfter(page.last().targetId, PAGE_SIZE)
        }
        return outcomes
    }

    companion object {
        private const val PAGE_SIZE: Int = 200
        private const val AUDIT_ACTION = "ARCHIVE_SEARCH_REINDEX"
        private const val AUDIT_TARGET = "ARCHIVE_SEARCH"
    }
}
