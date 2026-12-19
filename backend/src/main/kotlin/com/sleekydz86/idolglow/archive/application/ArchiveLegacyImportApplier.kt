package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveImportHash
import com.sleekydz86.idolglow.archive.domain.ArchiveImportPlaceRow
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRef
import com.sleekydz86.idolglow.archive.domain.ArchiveImportRefRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveImportSchoolRow
import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class ArchiveLegacyImportApplier(
    private val archiveLegacyImportService: ArchiveLegacyImportService,
    private val archiveImportRowJudge: ArchiveImportRowJudge,
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val archiveImportRefRepository: ArchiveImportRefRepository,
    private val archiveOutboxRecorder: ArchiveOutboxRecorder,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun importRows(requestedHash: String): ArchiveImportRunResult {
        val file = archiveLegacyImportService.loadBundle()
        if (file.hash != requestedHash) {
            val detail = "requested=$requestedHash current=${file.hash}"
            throw CustomException(ArchiveExceptionType.IMPORT_BUNDLE_CHANGED, detail)
        }
        val mapped = archiveLegacyImportService.mappedKeys().toSet()
        val now = LocalDateTime.now()
        val createdSchools =
            file.bundle.schools
                .filter { it.sourceKey !in mapped }
                .count { rowStep(it.sourceKey) { createSchool(it, now) } }
        val linkedPlaces =
            file.bundle.places
                .filter { it.sourceKey !in mapped }
                .count { rowStep(it.sourceKey) { linkPlace(it, now) } }
        log.info(
            "아카이브 이관 적용 source={} createdSchools={} linkedPlaces={}",
            ArchiveImportHash.LEGACY_SOURCE,
            createdSchools,
            linkedPlaces,
        )
        return ArchiveImportRunResult(createdSchools, linkedPlaces, file.bundle.templates.size)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun revertRows(mappedBefore: Set<String>): Int {
        val added =
            archiveImportRefRepository
                .findBySource(ArchiveImportHash.LEGACY_SOURCE)
                .filter { it.sourceKey !in mappedBefore }
        val created =
            added
                .filter { it.createdByImport && it.targetType == ArchiveTargetType.SCHOOL }
                .mapNotNull { ref -> archiveSchoolRepository.findByIdForUpdate(ref.targetId)?.let { ref to it } }
        val edited = created.filter { (ref, school) -> school.version != ref.importedVersion }
        if (edited.isNotEmpty()) {
            val keys = edited.joinToString(",") { (ref, school) -> "${ref.sourceKey}#${school.id}" }
            log.warn("아카이브 이관 되돌리기 멈춤 source={} editedRows={}", ArchiveImportHash.LEGACY_SOURCE, keys)
            throw CustomException(ArchiveExceptionType.IMPORT_REVERT_CONFLICT, "sourceKey=$keys")
        }
        created.forEach { (_, school) -> removeSchool(school) }
        added.forEach(archiveImportRefRepository::delete)
        return created.size
    }

    private fun createSchool(
        row: ArchiveImportSchoolRow,
        now: LocalDateTime,
    ): Boolean {
        val school = archiveSchoolRepository.save(ArchiveSchool.create(row.school.toDraft()))
        val snapshot = school.changeSnapshot()
        archiveOutboxRecorder.recordSchool(school.id, ArchiveChangeType.CREATED, school.version, snapshot)
        val hash = archiveLegacyImportService.rowHash(row)
        saveRef(row.sourceKey, ArchiveTargetType.SCHOOL, school.id, hash, true, school.version, now)
        return true
    }

    private fun linkPlace(
        row: ArchiveImportPlaceRow,
        now: LocalDateTime,
    ): Boolean {
        val place = archiveImportRowJudge.findPlace(row) ?: return false
        val hash = archiveLegacyImportService.rowHash(row)
        saveRef(row.sourceKey, ArchiveTargetType.GUIDE_PLACE, place.id, hash, false, place.version, now)
        return true
    }

    @Suppress("LongParameterList")
    private fun saveRef(
        sourceKey: String,
        targetType: ArchiveTargetType,
        targetId: Long,
        hash: String,
        created: Boolean,
        version: Long,
        now: LocalDateTime,
    ) {
        archiveImportRefRepository.save(
            ArchiveImportRef(
                sourceSystem = ArchiveImportHash.LEGACY_SOURCE,
                sourceKey = sourceKey,
                targetType = targetType,
                targetId = targetId,
                sourceHash = hash,
                createdByImport = created,
                importedVersion = version,
                importedAt = now,
            ),
        )
    }

    private fun removeSchool(school: ArchiveSchool) {
        val deletedVersion = school.retire()
        archiveSchoolRepository.delete(school)
        archiveOutboxRecorder.recordSchool(school.id, ArchiveChangeType.DELETED, deletedVersion, null)
    }

    private fun rowStep(
        sourceKey: String,
        step: () -> Boolean,
    ): Boolean =
        try {
            step()
        } catch (exception: CustomException) {
            failRow(sourceKey, exception.getExceptionType().errorCode, exception)
        } catch (exception: DataIntegrityViolationException) {
            failRow(sourceKey, "DATA_INTEGRITY_VIOLATION", exception)
        }

    private fun failRow(
        sourceKey: String,
        reason: String,
        cause: RuntimeException,
    ): Nothing {
        log.error(
            "아카이브 이관 행 실패 source={} sourceKey={} reason={}",
            ArchiveImportHash.LEGACY_SOURCE,
            sourceKey,
            reason,
            cause,
        )
        throw CustomException(ArchiveExceptionType.IMPORT_ROW_FAILED, "sourceKey=$sourceKey reason=$reason", cause)
    }

    companion object {
        private val log = LoggerFactory.getLogger(ArchiveLegacyImportApplier::class.java)
    }
}

data class ArchiveImportRunResult(
    val createdSchools: Int,
    val linkedPlaces: Int,
    val excludedTemplates: Int,
)
