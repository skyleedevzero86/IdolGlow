package com.sleekydz86.idolglow.productpackage.admin.adapter.web

import com.sleekydz86.idolglow.archive.adapter.web.ArchivePlaceSeed
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("후기가 있는 상품 삭제")
class AdminProductDeleteWithReviewPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc
    private lateinit var seed: ArchivePlaceSeed

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = ArchivePlaceSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from coupon_products")
        jdbcTemplate.update("delete from coupons")
        seed.clean()
    }

    @DisplayName("예약 없이 후기만 있는 상품도 지우지 않고 400 과 후기 안내를 돌려주며 상품과 후기는 그대로 남는다")
    @Test
    fun productWithReviewIsKept() {
        // given
        val product = seed.product("후기 있는 상품")
        seed.review(product, seed.user("후기작성"), 4, "좋았어요", 1)

        // when
        val result = mockMvc.perform(delete("/admin/products/$product").with(user("1").roles("ADMIN")))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("후기가 있는 상품은 삭제할 수 없습니다. 판매를 끝내거나 숨겨 주세요."))
        assertEquals(1, count("select count(*) from products where id = ?", product))
        assertEquals(1, count("select count(*) from product_reviews where product_id = ?", product))
    }

    @DisplayName("쿠폰 적용 상품으로 지정된 상품은 지우지 않고 400 과 쿠폰 안내를 돌려주며 상품과 지정은 그대로 남는다")
    @Test
    fun productInCouponIsKept() {
        // given
        val product = seed.product("쿠폰 지정 상품")
        val coupon =
            jdbcTemplate.queryForObject(
                "insert into coupons (name, guide_text, discount_type, discount_value, product_scope, issue_mode, " +
                    "issue_starts_at, issue_ends_at, valid_days, per_user_limit, issued_count, status, created_at, " +
                    "updated_at) values ('지정 쿠폰', '', 'FIXED_AMOUNT', 1000, 'SELECTED', 'CLAIM', now(), " +
                    "now() + interval '1 day', 7, 1, 0, 'DRAFT', now(), now()) returning id",
                Long::class.java,
            )!!
        jdbcTemplate.update("insert into coupon_products (coupon_id, product_id) values (?, ?)", coupon, product)

        // when
        val result = mockMvc.perform(delete("/admin/products/$product").with(user("1").roles("ADMIN")))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value(COUPON_MESSAGE))
        assertEquals(1, count("select count(*) from products where id = ?", product))
        assertEquals(1, count("select count(*) from coupon_products where product_id = ?", product))
    }

    @DisplayName("후기와 예약이 없는 상품은 지금처럼 지운다")
    @Test
    fun productWithoutReviewIsDeleted() {
        // given
        val product = seed.product("후기 없는 상품")

        // when
        val result = mockMvc.perform(delete("/admin/products/$product").with(user("1").roles("ADMIN")))

        // then
        result.andExpect(status().isNoContent)
        assertEquals(0, count("select count(*) from products where id = ?", product))
    }

    private fun count(
        sql: String,
        id: Long,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, id)!!

    companion object {
        private const val COUPON_MESSAGE = "쿠폰 적용 상품으로 지정된 상품은 삭제할 수 없습니다. 쿠폰에서 먼저 빼 주세요."
    }
}
