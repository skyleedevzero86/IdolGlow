package com.sleekydz86.idolglow.archive.infrastructure

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseFaq
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

@Converter
class ArchiveCourseFaqListConverter : AttributeConverter<List<ArchiveCourseFaq>, String> {
    override fun convertToDatabaseColumn(attribute: List<ArchiveCourseFaq>?): String =
        MAPPER.writeValueAsString(attribute.orEmpty().map { listOf(it.question, it.answer) })

    override fun convertToEntityAttribute(dbData: String?): List<ArchiveCourseFaq> =
        if (dbData.isNullOrBlank()) {
            emptyList()
        } else {
            MAPPER.readValue(dbData, PAIRS_TYPE).map { ArchiveCourseFaq(it[0], it[1]) }
        }

    companion object {
        private val MAPPER = ObjectMapper()
        private val PAIRS_TYPE = object : TypeReference<List<List<String>>>() {}
    }
}
