package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundle
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleFile
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleSource
import com.sleekydz86.idolglow.archive.domain.ArchiveImportHash
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper

@Component
class ClasspathArchiveImportBundleSource(
    private val objectMapper: ObjectMapper,
) : ArchiveImportBundleSource {
    override fun load(): ArchiveImportBundleFile {
        val bytes = ClassPathResource(BUNDLE_PATH).inputStream.use { it.readBytes() }
        val bundle =
            try {
                objectMapper.readValue(bytes, ArchiveImportBundle::class.java)
            } catch (exception: JacksonException) {
                throw CustomException(ArchiveExceptionType.IMPORT_BUNDLE_INVALID, "path=$BUNDLE_PATH", exception)
            }
        return ArchiveImportBundleFile(bundle, ArchiveImportHash.of(bytes))
    }

    companion object {
        const val BUNDLE_PATH: String = "archive-import/legacy-screen-v1.json"
    }
}
