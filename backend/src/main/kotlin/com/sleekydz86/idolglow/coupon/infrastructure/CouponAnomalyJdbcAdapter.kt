package com.sleekydz86.idolglow.coupon.infrastructure

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.LocalDateTime

data class CouponPaymentRow(
    val userCouponId: Long,
    val couponId: Long,
    val userId: Long,
    val couponStatus: String,
    val reservationId: Long?,
    val paymentId: Long?,
    val paymentStatus: String?,
    val updatedAt: LocalDateTime?,
)

@Repository
class CouponAnomalyJdbcAdapter(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
) {
    fun reservedWithClosedPayment(
        cutoff: LocalDateTime,
        limit: Int,
    ): List<CouponPaymentRow> =
        rows("uc.status = 'RESERVED' AND p.status IN (:closed) AND uc.updated_at < :cutoff", cutoff, limit)

    fun usedWithBrokenPayment(limit: Int): List<CouponPaymentRow> =
        rows("uc.status = 'USED' AND (p.id IS NULL OR p.status NOT IN (:usedOk))", null, limit)

    fun staleReserved(
        cutoff: LocalDateTime,
        limit: Int,
    ): List<CouponPaymentRow> =
        rows("uc.status = 'RESERVED' AND p.status IN (:open) AND uc.updated_at < :cutoff", cutoff, limit)

    fun expirableAvailableIds(
        now: LocalDateTime,
        limit: Int,
    ): List<Long> =
        jdbcTemplate.queryForList(
            "SELECT uc.id FROM user_coupons uc JOIN coupons c ON c.id = uc.coupon_id " +
                "WHERE uc.status = 'AVAILABLE' AND (uc.expires_at <= :now OR c.status = 'ENDED') " +
                    "ORDER BY uc.id LIMIT :limit",
            mapOf("now" to now, "limit" to limit),
            Long::class.java,
        )

    fun countUsedWithBrokenPayment(): Int =
        count("uc.status = 'USED' AND (p.id IS NULL OR p.status NOT IN (:usedOk))", null)

    fun countStaleReserved(cutoff: LocalDateTime): Int =
        count("uc.status = 'RESERVED' AND p.status IN (:open) AND uc.updated_at < :cutoff", cutoff)

    private fun rows(
        condition: String,
        cutoff: LocalDateTime?,
        limit: Int,
    ): List<CouponPaymentRow> =
        jdbcTemplate.query(
            "$SELECT_ROWS WHERE $condition ORDER BY uc.id LIMIT :limit",
            params(cutoff) + ("limit" to limit),
            ::mapRow,
        )

    private fun count(
        condition: String,
        cutoff: LocalDateTime?,
    ): Int =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM user_coupons uc LEFT JOIN payments p ON p.id = uc.payment_id WHERE $condition",
            params(cutoff),
            Int::class.java,
        ) ?: 0

    private fun params(cutoff: LocalDateTime?): Map<String, Any?> =
        mapOf("closed" to CLOSED, "usedOk" to USED_OK, "open" to OPEN, "cutoff" to cutoff)

    private fun mapRow(
        rs: ResultSet,
        @Suppress("UNUSED_PARAMETER") rowNum: Int,
    ): CouponPaymentRow =
        CouponPaymentRow(
            userCouponId = rs.getLong("id"),
            couponId = rs.getLong("coupon_id"),
            userId = rs.getLong("user_id"),
            couponStatus = rs.getString("status"),
            reservationId = rs.getObject("reservation_id", java.lang.Long::class.java)?.toLong(),
            paymentId = rs.getObject("payment_id", java.lang.Long::class.java)?.toLong(),
            paymentStatus = rs.getString("payment_status"),
            updatedAt = rs.getTimestamp("updated_at")?.toLocalDateTime(),
        )

    companion object {
        private const val SELECT_ROWS =
            "SELECT uc.id, uc.coupon_id, uc.user_id, uc.status, uc.reservation_id, uc.payment_id, uc.updated_at, " +
                "p.status AS payment_status FROM user_coupons uc LEFT JOIN payments p ON p.id = uc.payment_id"
        val CLOSED = listOf("SUCCEEDED", "FAILED", "CANCELED", "EXPIRED", "REFUNDED")
        private val USED_OK = listOf("SUCCEEDED", "REFUNDING")
        private val OPEN = listOf("PENDING", "CONFIRMING")
    }
}
