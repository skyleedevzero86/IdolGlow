package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.wish.application.dto.WishGalleryRow
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

@Repository
class WishGalleryJdbcAdapter(
    private val jdbcTemplate: JdbcTemplate,
) {
    fun findPage(
        userId: Long,
        offset: Long,
        size: Int,
    ): List<WishGalleryRow> =
        jdbcTemplate.query(PAGE_SQL, { rs, _ ->
            WishGalleryRow(
                kind = WishKind.valueOf(rs.getString("kind")),
                wishId = rs.getLong("wish_id"),
                wishedAt = rs.getTimestamp("created_at").toLocalDateTime(),
                productId = rs.getLong("product_id"),
                slotId = rs.getLong("slot_id").takeUnless { rs.wasNull() },
            )
        }, userId, userId, size, offset)

    fun count(userId: Long): Long =
        jdbcTemplate.queryForObject(COUNT_SQL, Long::class.java, userId, userId) ?: 0L

    private companion object {
        val PAGE_SQL =
            """
            select g.kind, g.wish_id, g.created_at, g.product_id, g.slot_id
            from (
                select 'PRODUCT' as kind, 1 as kind_order, w.id as wish_id, w.created_at,
                       w.product_id, null as slot_id
                from wishes w
                where w.user_id = ?
                union all
                select 'SLOT' as kind, 0 as kind_order, sw.id as wish_id, sw.created_at,
                       rs.product_id, sw.reservation_slot_id as slot_id
                from slot_wishes sw
                join reservation_slots rs on rs.id = sw.reservation_slot_id
                where sw.user_id = ?
            ) g
            order by g.created_at desc, g.kind_order asc, g.wish_id desc
            limit ? offset ?
            """.trimIndent()

        val COUNT_SQL =
            """
            select (select count(*) from wishes where user_id = ?)
                 + (select count(*) from slot_wishes where user_id = ?)
            """.trimIndent()
    }
}
