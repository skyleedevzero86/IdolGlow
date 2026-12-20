package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductLink
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceReviewRow
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class ArchivePlaceProductJdbcAdapter(
    private val jdbc: NamedParameterJdbcTemplate,
) : ArchivePlaceProductRepository {
    override fun findByPlaceIds(placeIds: Collection<Long>): List<ArchivePlaceProductLink> {
        if (placeIds.isEmpty()) return emptyList()
        return jdbc.query(LINKS_SQL, MapSqlParameterSource("ids", placeIds)) { rs, _ ->
            ArchivePlaceProductLink(rs.getLong("place_id"), rs.getLong("product_id"), rs.getInt("display_order"))
        }
    }

    override fun replace(
        placeId: Long,
        productIds: List<Long>,
        now: LocalDateTime,
    ) {
        jdbc.update(DELETE_SQL, MapSqlParameterSource("placeId", placeId))
        val rows =
            productIds
                .mapIndexed { order, productId ->
                    MapSqlParameterSource()
                        .addValue("placeId", placeId)
                        .addValue("productId", productId)
                        .addValue("order", order)
                        .addValue("now", now)
                }.toTypedArray()
        if (rows.isNotEmpty()) jdbc.batchUpdate(INSERT_SQL, rows)
    }

    override fun existingProductIds(productIds: Collection<Long>): Set<Long> {
        if (productIds.isEmpty()) return emptySet()
        return jdbc
            .queryForList(EXISTING_SQL, MapSqlParameterSource("ids", productIds), Long::class.java)
            .toSet()
    }

    override fun bookedCounts(productIds: Collection<Long>): Map<Long, Long> {
        if (productIds.isEmpty()) return emptyMap()
        return jdbc
            .query(BOOKED_SQL, MapSqlParameterSource("ids", productIds)) { rs, _ ->
                rs.getLong("product_id") to rs.getLong("booked")
            }.toMap()
    }

    override fun recentReviews(
        productIds: Collection<Long>,
        size: Int,
    ): List<ArchivePlaceReviewRow> {
        if (productIds.isEmpty()) return emptyList()
        val params = MapSqlParameterSource("ids", productIds).addValue("size", size)
        return jdbc.query(REVIEWS_SQL, params) { rs, _ ->
            ArchivePlaceReviewRow(
                reviewId = rs.getLong("id"),
                productId = rs.getLong("product_id"),
                rating = rs.getInt("rating"),
                content = rs.getString("content"),
                writtenAt = rs.getTimestamp("created_at").toLocalDateTime(),
                verifiedPurchase = rs.getBoolean("verified"),
            )
        }
    }

    private companion object {
        const val DELETE_SQL = "DELETE FROM archive_place_products WHERE place_id = :placeId"
        const val EXISTING_SQL = "SELECT id FROM products WHERE id IN (:ids)"
        const val LINKS_SQL =
            "SELECT place_id, product_id, display_order FROM archive_place_products " +
                "WHERE place_id IN (:ids) ORDER BY place_id, display_order, product_id"
        const val INSERT_SQL =
            "INSERT INTO archive_place_products (place_id, product_id, display_order, created_at) " +
                "VALUES (:placeId, :productId, :order, :now)"
        const val BOOKED_SQL =
            "SELECT s.product_id, COUNT(*) AS booked FROM reservations r " +
                "JOIN reservation_slots s ON s.id = r.reservation_slot_id " +
                "JOIN payments p ON p.reservation_id = r.id " +
                "WHERE s.product_id IN (:ids) AND r.status IN ('BOOKED', 'COMPLETED') AND p.status = 'SUCCEEDED' " +
                "GROUP BY s.product_id"
        const val REVIEWS_SQL =
            "SELECT r.id, r.product_id, r.rating, r.content, r.created_at, " +
                "(r.reservation_id IS NOT NULL) AS verified FROM product_reviews r " +
                "WHERE r.product_id IN (:ids) AND r.hidden_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM users u WHERE u.id = r.user_id AND u.account_status = 'WITHDRAWN') " +
                "ORDER BY r.created_at DESC, r.id DESC LIMIT :size"
    }
}
