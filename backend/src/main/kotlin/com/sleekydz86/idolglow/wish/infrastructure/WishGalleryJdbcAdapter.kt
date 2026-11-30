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
                productId = rs.getLong("product_id").takeUnless { rs.wasNull() },
                slotId = rs.getLong("slot_id").takeUnless { rs.wasNull() },
                luckyDrawId = rs.getLong("lucky_draw_id").takeUnless { rs.wasNull() },
            )
        }, userId, userId, userId, userId, size, offset)

    fun count(userId: Long): Long =
        jdbcTemplate.queryForObject(COUNT_SQL, Long::class.java, userId, userId, userId, userId) ?: 0L

    private companion object {
        val PAGE_SQL =
            """
            select g.kind, g.wish_id, g.created_at, g.product_id, g.slot_id, g.lucky_draw_id
            from (
                select 'PRODUCT' as kind, 1 as kind_order, w.id as wish_id, w.created_at,
                       w.product_id, nullif(0, 0) as slot_id, nullif(0, 0) as lucky_draw_id
                from wishes w
                where w.user_id = ?
                union all
                select 'SLOT' as kind, 0 as kind_order, sw.id as wish_id, sw.created_at,
                       rs.product_id, sw.reservation_slot_id as slot_id, nullif(0, 0) as lucky_draw_id
                from slot_wishes sw
                join reservation_slots rs on rs.id = sw.reservation_slot_id
                where sw.user_id = ?
                union all
                select 'EVENT_INFO' as kind, 2 as kind_order, ew.id as wish_id, ew.created_at,
                       nullif(0, 0) as product_id, nullif(0, 0) as slot_id,
                       nullif(0, 0) as lucky_draw_id
                from event_info_wishes ew
                where ew.user_id = ?
                union all
                select 'LUCKY_DRAW' as kind, 3 as kind_order, lw.id as wish_id, lw.created_at,
                       nullif(0, 0) as product_id, nullif(0, 0) as slot_id,
                       lw.lucky_draw_id
                from lucky_draw_wishes lw
                where lw.user_id = ?
            ) g
            order by g.created_at desc, g.kind_order asc, g.wish_id desc
            limit ? offset ?
            """.trimIndent()

        val COUNT_SQL =
            """
            select (select count(*) from wishes where user_id = ?)
                 + (select count(*) from slot_wishes where user_id = ?)
                 + (select count(*) from event_info_wishes where user_id = ?)
                 + (select count(*) from lucky_draw_wishes where user_id = ?)
            """.trimIndent()
    }
}
