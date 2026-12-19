package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveImportHash
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.ops.application.port.OpsChangeHandler
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper

@Component
class ArchiveLegacyImportChangeHandler(
    private val archiveLegacyImportService: ArchiveLegacyImportService,
    private val archiveLegacyImportApplier: ArchiveLegacyImportApplier,
    private val objectMapper: ObjectMapper,
) : OpsChangeHandler {
    override val type: String = TYPE

    override fun auditNote(payload: String): String = "bundleHash=${runCatching { hashOf(payload) }.getOrDefault("")}"

    override fun validate(
        target: String,
        payload: String,
    ) {
        val current = archiveLegacyImportService.loadBundle().hash
        if (target != ArchiveImportHash.LEGACY_SOURCE || hashOf(payload) != current) {
            throw CustomException(ArchiveExceptionType.IMPORT_REQUEST_INVALID, "target=$target")
        }
    }

    override fun snapshot(target: String): String =
        objectMapper.writeValueAsString(ImportSnapshot(archiveLegacyImportService.mappedKeys()))

    override fun apply(
        target: String,
        payload: String,
    ) {
        archiveLegacyImportApplier.importRows(hashOf(payload))
    }

    override fun revert(
        target: String,
        beforeSnapshot: String,
    ) {
        val before = objectMapper.readValue(beforeSnapshot, ImportSnapshot::class.java)
        archiveLegacyImportApplier.revertRows(before.mappedKeys.toSet())
    }

    private fun hashOf(payload: String): String =
        try {
            objectMapper.readTree(payload).path(HASH_FIELD).asString("")
        } catch (exception: JacksonException) {
            throw CustomException(ArchiveExceptionType.IMPORT_REQUEST_INVALID, "payload", exception)
        }

    data class ImportSnapshot(
        val mappedKeys: List<String> = emptyList(),
    )

    companion object {
        const val TYPE: String = "ARCHIVE_LEGACY_IMPORT"
        private const val HASH_FIELD = "bundleHash"
    }
}
