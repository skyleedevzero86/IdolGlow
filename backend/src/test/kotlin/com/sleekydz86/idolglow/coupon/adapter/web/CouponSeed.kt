package com.sleekydz86.idolglow.coupon.adapter.web

import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

class CouponSeed(
    private val jdbcTemplate: JdbcTemplate,
) {
    private val userIds = mutableListOf<Long>()

    fun clean() {
        jdbcTemplate.update("delete from coupon_histories")
        jdbcTemplate.update("delete from user_coupons")
        jdbcTemplate.update("delete from coupon_products")
        jdbcTemplate.update("delete from coupons")
        jdbcTemplate.update("delete from admin_audit_logs where action_code like 'COUPON_%'")
        userIds.chunked(CHUNK).forEach { ids ->
            jdbcTemplate.update("delete from users where id in (${ids.joinToString(",")})")
        }
        userIds.clear()
    }

    fun user(
        role: String = "USER",
        status: String = "APPROVED",
    ): Long {
        val id =
            jdbcTemplate.queryForObject(
                "insert into users (email, nickname, role, account_status, login_fail_count, " +
                    "password_change_daily_count, temporary_password_required) " +
                    "values (?, ?, ?, ?, 0, 0, false) returning id",
                Long::class.java,
                "${UUID.randomUUID()}@coupon.test",
                "cp${UUID.randomUUID().toString().take(NICK)}",
                role,
                status,
            )!!
        userIds += id
        return id
    }

    fun users(count: Int): List<Long> = (1..count).map { user() }

    @Suppress("LongParameterList")
    fun coupon(
        status: String = "ACTIVE",
        issueMode: String = "CLAIM",
        perUserLimit: Int = 1,
        totalLimit: Int? = 100,
        name: String = "선착순 쿠폰",
        startsOffsetDays: Int = -1,
    ): Long =
        jdbcTemplate.queryForObject(
            "insert into coupons (name, guide_text, discount_type, discount_value, product_scope, issue_mode, " +
                "issue_starts_at, issue_ends_at, valid_days, per_user_limit, total_limit, issued_count, status, " +
                "created_at, updated_at) values (?, '', 'FIXED_AMOUNT', 3000, 'ALL', ?, " +
                "now() + (? * interval '1 day'), now() + interval '10 day', 7, ?, ?, 0, ?, now(), now()) returning id",
            Long::class.java,
            name,
            issueMode,
            startsOffsetDays,
            perUserLimit,
            totalLimit,
            status,
        )!!

    @Suppress("LongParameterList")
    fun discountCoupon(
        type: String = "FIXED_AMOUNT",
        value: Long = 3000,
        max: Long? = null,
        minOrder: Long? = null,
        products: List<Long> = emptyList(),
        perUserLimit: Int = 1,
    ): Long {
        val id =
            jdbcTemplate.queryForObject(
                "insert into coupons (name, guide_text, discount_type, discount_value, max_discount_amount, " +
                    "min_order_amount, product_scope, issue_mode, issue_starts_at, issue_ends_at, valid_days, " +
                    "per_user_limit, total_limit, issued_count, status, created_at, updated_at) values " +
                    "('할인 쿠폰', '', ?, ?, ?, ?, ?, 'CLAIM', now() - interval '1 day', now() + interval '10 day', 7, " +
                    "?, 100, 0, 'ACTIVE', now(), now()) returning id",
                Long::class.java,
                type,
                value,
                max,
                minOrder,
                if (products.isEmpty()) "ALL" else "SELECTED",
                perUserLimit,
            )!!
        products.forEach {
            jdbcTemplate.update("insert into coupon_products (coupon_id, product_id) values (?, ?)", id, it)
        }
        return id
    }

    fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    companion object {
        private const val CHUNK = 500
        private const val NICK = 8
    }
}
