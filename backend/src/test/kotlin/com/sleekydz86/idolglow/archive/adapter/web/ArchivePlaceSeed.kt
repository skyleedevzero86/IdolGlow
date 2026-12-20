package com.sleekydz86.idolglow.archive.adapter.web

import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDate
import java.util.UUID

class ArchivePlaceSeed(
    private val jdbcTemplate: JdbcTemplate,
) {
    private val productIds = mutableListOf<Long>()
    private val userIds = mutableListOf<Long>()

    fun clean() {
        jdbcTemplate.update("delete from archive_place_products")
        jdbcTemplate.update("delete from archive_guide_places")
        if (productIds.isNotEmpty()) {
            val ids = productIds.joinToString(",")
            jdbcTemplate.update("delete from product_reviews where product_id in ($ids)")
            jdbcTemplate.update(
                "delete from payments where reservation_id in (select r.id from reservations r " +
                    "join reservation_slots s on s.id = r.reservation_slot_id where s.product_id in ($ids))",
            )
            jdbcTemplate.update(
                "delete from reservations where reservation_slot_id in " +
                    "(select id from reservation_slots where product_id in ($ids))",
            )
            jdbcTemplate.update("delete from reservation_slots where product_id in ($ids)")
            jdbcTemplate.update("delete from products where id in ($ids)")
        }
        if (userIds.isNotEmpty()) jdbcTemplate.update("delete from users where id in (${userIds.joinToString(",")})")
        productIds.clear()
        userIds.clear()
    }

    fun place(
        code: String,
        kind: String = "FOOD",
        status: String = "PUBLISHED",
    ): Long {
        jdbcTemplate.update(
            "insert into archive_guide_places (kind, code, category, name, " +
            "price, rating, review_count, image_urls, tags, " +
                "display_order, version, status, created_at, updated_at) " +
                "values (?, ?, 'korean', ?, 10000, 4.9, 139, '[]', '[]', 1, 1, ?, now(), now())",
            kind,
            code,
            "장소 $code",
            status,
        )
        return jdbcTemplate.queryForObject(
            "select id from archive_guide_places where kind = ? and code = ?",
            Long::class.java,
            kind,
            code,
        )!!
    }

    fun product(
        name: String,
        reviewCount: Long = 0,
        ratingSum: Long = 0,
    ): Long {
        val id =
            jdbcTemplate.queryForObject(
                "insert into products (name, description, base_price, " +
                "review_count, rating_sum, wish_count, is_recommended, " +
                    "recommendation_score, product_kind, slot_capacity, per_member_limit, created_at, updated_at) " +
                    "values (?, '장소 집계 시험', 10000, ?, ?, 0, false, 0, 'PLACE', 1, 1, now(), now()) returning id",
                Long::class.java,
                name,
                reviewCount,
                ratingSum,
            )!!
        productIds += id
        return id
    }

    fun discount(
        productId: Long,
        rate: Int,
        from: LocalDate,
        to: LocalDate,
    ) {
        jdbcTemplate.update(
            "update products set event_starts_on = ?, event_ends_on = ?, event_price_type = 'DISCOUNT_RATE', " +
                "event_discount_rate = ? where id = ?",
            from,
            to,
            rate,
            productId,
        )
    }

    fun endSale(productId: Long) {
        jdbcTemplate.update(
            "update products set sale_starts_at = now() - interval '10 day', " +
            "sale_ends_at = now() - interval '1 day' where id = ?",
            productId,
        )
    }

    fun link(
        placeId: Long,
        vararg products: Long,
    ) {
        products.forEachIndexed { order, productId ->
            jdbcTemplate.update(
                "insert into archive_place_products (place_id, product_id, " +
                "display_order, created_at) values (?, ?, ?, now())",
                placeId,
                productId,
                order,
            )
        }
    }

    fun user(
        name: String,
        withdrawn: Boolean = false,
    ): Long {
        val id =
            jdbcTemplate.queryForObject(
                "insert into users (email, nickname, role, account_status, " +
                "login_fail_count, password_change_daily_count, " +
                    "temporary_password_required) values (?, ?, 'USER', 'APPROVED', 0, 0, false) returning id",
                Long::class.java,
                "${UUID.randomUUID()}@idolglow.test",
                name.take(NICKNAME_MAX),
            )!!
        if (withdrawn) jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", id)
        userIds += id
        return id
    }

    @Suppress("LongParameterList")
    fun review(
        productId: Long,
        userId: Long,
        rating: Int,
        content: String,
        daysAgo: Long,
        hidden: Boolean = false,
    ) {
        jdbcTemplate.update(
            "insert into product_reviews (product_id, user_id, rating, content, " +
            "helpful_count, hidden_at, created_at, updated_at) " +
                "values (?, ?, ?, ?, 0, ${if (hidden) "now()" else "null"}, now() - (? * interval '1 day'), now())",
            productId,
            userId,
            rating,
            content,
            daysAgo,
        )
    }

    fun reservation(
        productId: Long,
        userId: Long,
        reservationStatus: String,
        paymentStatus: String,
        visitDaysAgo: Int = 0,
    ): Long {
        val slotId =
            jdbcTemplate.queryForObject(
                "insert into reservation_slots (product_id, reservation_date, " +
                "start_time, end_time, is_booked, slot_kind, " +
                    "created_at, updated_at) " +
                    "values (?, current_date + (select count(*) from reservation_slots where product_id = ?)::int, " +
                    "'10:00', '11:00', false, 'TIME', now(), now()) returning id",
                Long::class.java,
                productId,
                productId,
            )!!
        val reservationId =
            jdbcTemplate.queryForObject(
                "insert into reservations (reservation_slot_id, user_id, " +
                "visit_date, visit_start_time, visit_end_time, " +
                    "total_price, membership_discount, booking_channel, quantity, status, created_at, updated_at) " +
                    "values (?, ?, current_date - ?, '10:00', '11:00', 10000, 0, " +
                    "'NORMAL', 1, ?, now(), now()) returning id",
                Long::class.java,
                slotId,
                userId,
                visitDaysAgo,
                reservationStatus,
            )!!
        val reference = UUID.randomUUID().toString()
        jdbcTemplate.update(
            "insert into payments (reservation_id, provider, " +
            "payment_reference, payment_no, order_id, amount, cancel_amount, " +
                "status, created_at, updated_at) values (?, 'MOCK', ?, ?, ?, 10000, 0, ?, now(), now())",
            reservationId,
            reference,
            reference.take(PAYMENT_NO_MAX),
            reference,
            paymentStatus,
        )
        return reservationId
    }

    private companion object {
        const val NICKNAME_MAX = 10
        const val PAYMENT_NO_MAX = 32
    }
}
