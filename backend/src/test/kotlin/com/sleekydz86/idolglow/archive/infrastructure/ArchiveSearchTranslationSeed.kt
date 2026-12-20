package com.sleekydz86.idolglow.archive.infrastructure

import org.springframework.jdbc.core.JdbcTemplate

class ArchiveSearchTranslationSeed(
    private val jdbcTemplate: JdbcTemplate,
) {
    private val keys = mutableListOf<Pair<String, String>>()

    fun translation(
        type: String,
        key: String,
        locale: String,
        status: String,
        fieldsJson: String?,
    ) {
        keys += type to key
        jdbcTemplate.update(
            "insert into content_translation (content_type, content_key, locale, source_hash, status, priority, " +
                "fields_json, origin, attempts, report_count, translated_at, created_at, updated_at) " +
                "values (?, ?, ?, 'hash', ?, 0, ?, 'MACHINE', 0, 0, now(), now(), now())",
            type,
            key,
            locale,
            status,
            fieldsJson,
        )
    }

    fun clean() {
        keys.distinct().forEach { (type, key) ->
            jdbcTemplate.update("delete from content_translation where content_type = ? and content_key = ?", type, key)
        }
        keys.clear()
    }
}
