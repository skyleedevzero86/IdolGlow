package com.sleekydz86.idolglow.archive.domain

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper

@Converter
class ArchiveStringListConverter : AttributeConverter<List<String>, String> {
    override fun convertToDatabaseColumn(attribute: List<String>?): String =
        MAPPER.writeValueAsString(attribute.orEmpty())

    override fun convertToEntityAttribute(dbData: String?): List<String> =
        if (dbData.isNullOrBlank()) emptyList() else MAPPER.readValue(dbData, LIST_TYPE)

    companion object {
        private val MAPPER = ObjectMapper()
        private val LIST_TYPE = object : TypeReference<List<String>>() {}
    }
}
