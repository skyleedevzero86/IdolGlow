package com.sleekydz86.idolglow.storage.infrastructure

import com.sleekydz86.idolglow.storage.application.port.out.StorageReferencePort
import com.sleekydz86.idolglow.storage.domain.StorageReferenceKey
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Component

@Component
class StorageReferenceJdbcAdapter(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
) : StorageReferencePort {
    override fun referencedKeys(bucket: String): Set<String> {
        val params = MapSqlParameterSource("bucket", bucket)
        val urls = jdbcTemplate.queryForList(URL_SQL, params, String::class.java)
        val keys = jdbcTemplate.queryForList(KEY_SQL, params, String::class.java)
        val fromUrls = urls.mapNotNull { StorageReferenceKey.fromUrl(it, bucket) }
        return (fromUrls + keys.mapNotNull(StorageReferenceKey::fromKey)).toSet()
    }

    companion object {
        private const val URL_SQL =
            "SELECT profile_image_url FROM users WHERE profile_image_url IS NOT NULL " +
                "UNION ALL SELECT url FROM images WHERE url IS NOT NULL " +
                "UNION ALL SELECT banner_image FROM tb_banner WHERE banner_image IS NOT NULL " +
                "UNION ALL SELECT image FROM tb_main_image WHERE image IS NOT NULL " +
                "UNION ALL SELECT popup_img_path FROM tb_popup_manage WHERE popup_img_path IS NOT NULL"
        private const val KEY_SQL = "SELECT object_key FROM editor_assets WHERE bucket_name = :bucket"
    }
}
