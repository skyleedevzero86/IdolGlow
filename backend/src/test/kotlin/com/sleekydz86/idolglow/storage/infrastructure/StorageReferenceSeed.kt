package com.sleekydz86.idolglow.storage.infrastructure

import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

class StorageReferenceSeed(
    private val jdbcTemplate: JdbcTemplate,
    private val uuidAsText: Boolean,
) {
    val token: String = "st" + ThreadLocalRandom.current().nextInt(100_000, 999_999)

    private val assetIds = mutableListOf<Any>()

    init {
        if (!uuidAsText) jdbcTemplate.execute(POSTGRES_EDITOR_ASSETS)
    }

    fun profile(
        userId: Long,
        url: String,
    ) {
        jdbcTemplate.update("UPDATE users SET profile_image_url = ? WHERE id = ?", url, userId)
    }

    fun image(url: String) {
        val now = Timestamp.from(Instant.now())
        jdbcTemplate.update(IMAGE_SQL, AGGREGATE_ID, token, url, now, now)
    }

    fun siteContent(
        table: String,
        column: String,
        url: String,
    ) {
        val idColumn = ID_COLUMNS.getValue(table)
        jdbcTemplate.update("INSERT INTO $table ($idColumn, $column) VALUES (?, ?)", "$token${table.length}", url)
    }

    fun editorAsset(
        bucket: String,
        key: String,
    ) {
        val id: Any = if (uuidAsText) UUID.randomUUID().toString() else UUID.randomUUID()
        assetIds += id
        jdbcTemplate.update(ASSET_SQL, id, key, bucket, Timestamp.from(Instant.now()))
    }

    fun clean() {
        ID_COLUMNS.forEach { (table, idColumn) ->
            jdbcTemplate.update("DELETE FROM $table WHERE $idColumn LIKE ?", "$token%")
        }
        jdbcTemplate.update("DELETE FROM images WHERE unique_filename = ?", token)
        assetIds.forEach { jdbcTemplate.update("DELETE FROM editor_assets WHERE id = ?", it) }
    }

    companion object {
        private const val AGGREGATE_ID = 987_654_321L
        private val ID_COLUMNS =
            mapOf("tb_banner" to "banner_id", "tb_main_image" to "image_id", "tb_popup_manage" to "popup_id")
        private const val IMAGE_SQL =
            "INSERT INTO images (aggregate_type, aggregate_id, original_filename, unique_filename, extension, " +
                "file_size, url, sort_order, created_at, updated_at) " +
                "VALUES ('PRODUCT', ?, 'a.jpg', ?, 'jpg', 1, ?, 0, ?, ?)"
        private const val ASSET_SQL =
            "INSERT INTO editor_assets (id, object_key, bucket_name, original_file_name, content_type, " +
                "file_size, uploaded_at) VALUES (?, ?, ?, 'a.jpg', 'image/jpeg', 1, ?)"
        private const val POSTGRES_EDITOR_ASSETS =
            "create table if not exists editor_assets (id uuid primary key, " +
                "object_key varchar(255) not null unique, bucket_name varchar(80) not null, " +
                "original_file_name varchar(255) not null, content_type varchar(160) not null, " +
                "file_size bigint not null, uploaded_at timestamptz not null)"
    }
}
