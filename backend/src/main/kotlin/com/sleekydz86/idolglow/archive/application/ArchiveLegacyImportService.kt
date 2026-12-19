package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportReconciliationResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportRowResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportVerdictCount
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleFile
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleSource
import com.sleekydz86.idolglow.archive.domain.ArchiveImportHash
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRef
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRefRepository
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper

@Service
@Transactional(readOnly = true)
class ArchiveLegacyImportService(
    private val archiveImportBundleSource: ArchiveImportBundleSource,
    private val archiveImportRowJudge: ArchiveImportRowJudge,
    private val archiveImportRefRepository: ArchiveImportRefRepository,
    private val objectMapper: ObjectMapper,
) {
    fun reconcile(): ArchiveImportReconciliationResponse {
        val file = loadBundle()
        val refs = refsByKey()
        val rows =
            file.bundle.schools.map { archiveImportRowJudge.schoolRow(it, refs[it.sourceKey]) } +
                file.bundle.places.map { archiveImportRowJudge.placeRow(it, refs[it.sourceKey]) } +
                file.bundle.templates.map(archiveImportRowJudge::templateRow)
        return ArchiveImportReconciliationResponse(
            source = ArchiveImportHash.LEGACY_SOURCE,
            bundleHash = file.hash,
            counts = countsOf(rows),
            rows = rows,
        )
    }

    fun loadBundle(): ArchiveImportBundleFile {
        val file = archiveImportBundleSource.load()
        if (file.bundle.source != ArchiveImportHash.LEGACY_SOURCE || file.bundle.hasDuplicateKeys()) {
            throw CustomException(ArchiveExceptionType.IMPORT_BUNDLE_INVALID, "source=${file.bundle.source}")
        }
        return file
    }

    fun mappedKeys(): List<String> =
        archiveImportRefRepository.findBySource(ArchiveImportHash.LEGACY_SOURCE).map { it.sourceKey }

    fun rowHash(row: Any): String = ArchiveImportHash.of(objectMapper.writeValueAsBytes(row))

    private fun refsByKey(): Map<String, ArchiveImportRef> =
        archiveImportRefRepository.findBySource(ArchiveImportHash.LEGACY_SOURCE).associateBy { it.sourceKey }

    private fun countsOf(rows: List<ArchiveImportRowResponse>): List<ArchiveImportVerdictCount> =
        rows
            .groupingBy { it.targetType to it.verdict }
            .eachCount()
            .map { (key, count) -> ArchiveImportVerdictCount(key.first, key.second, count) }
            .sortedWith(compareBy({ it.targetType }, { it.verdict }))
}
