package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@DisplayName("쿠폰 정의·발급 API")
class CouponApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc
    private lateinit var seed: CouponSeed

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = CouponSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("관리자가 만든 쿠폰은 DRAFT 이고 한글·이모지·일본어·중국어 이름을 잘라 그대로 저장하며 감사 기록을 남긴다")
    @Test
    fun adminCreatesCoupon() {
        // given
        val admin = seed.user(role = "ADMIN")
        val name = "\u00A0첫 예약 🎫 割引 优惠 "

        // when
        val result = mockMvc.perform(json(post("/admin/coupons"), admin, UserRole.ADMIN, body(name = name)))

        // then
        result.andExpect(status().isCreated).andExpect(jsonPath("$.status").value("DRAFT"))
        val stored = jdbcTemplate.queryForObject("select name from coupons", String::class.java)
        assertEquals("첫 예약 🎫 割引 优惠", stored)
        assertEquals(1, seed.count("select count(*) from admin_audit_logs where action_code = 'COUPON_CREATE'"))
    }

    @DisplayName("회원이 관리자 쿠폰 API 를 부르면 403 이고 쿠폰이 생기지 않는다")
    @Test
    fun memberCannotCreate() {
        // given
        val member = seed.user()

        // when
        val result = mockMvc.perform(json(post("/admin/coupons"), member, UserRole.USER, body()))

        // then
        result.andExpect(status().isForbidden)
        assertEquals(0, seed.count("select count(*) from coupons"))
    }

    @DisplayName("로그인하지 않으면 쿠폰을 받을 수 없고 발급 수도 늘지 않는다")
    @Test
    fun anonymousCannotClaim() {
        // given
        val coupon = seed.coupon()

        // when
        val result = mockMvc.perform(post("/mypage/coupons/$coupon/claim"))

        // then
        result.andExpect(status().isUnauthorized)
        assertEquals(0, seed.count("select issued_count from coupons where id = ?", coupon))
    }

    @DisplayName("회원이 받은 쿠폰은 발급 뒤 7일 기한의 AVAILABLE 이고 두 번째 받기는 409 COUPON_ISSUE_LIMIT 이다")
    @Test
    fun memberClaimsOnce() {
        // given
        val coupon = seed.coupon()
        val member = seed.user()

        // when
        val first = mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))
        val second = mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))

        // then
        first.andExpect(status().isCreated).andExpect(jsonPath("$.status").value("AVAILABLE"))
        second.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_ISSUE_LIMIT"))
        val days =
            jdbcTemplate.queryForObject(
                "select round(extract(epoch from expires_at - created_at) / 86400)::int " +
                    "from user_coupons where user_id = ?",
                Int::class.java,
                member,
            )
        assertEquals(DAYS, days)
        assertEquals(1, seed.count("select issued_count from coupons where id = ?", coupon))
    }

    @DisplayName("DRAFT·PAUSED·관리자 지정 쿠폰과 발급 기간 전 쿠폰은 회원이 받을 수 없다")
    @Test
    fun notIssuableCoupons() {
        // given
        val member = seed.user()
        val coupons =
            listOf(
                seed.coupon(status = "DRAFT"),
                seed.coupon(status = "PAUSED"),
                seed.coupon(issueMode = "ADMIN"),
                seed.coupon(startsOffsetDays = 1),
            )

        // when
        val results = coupons.map { mockMvc.perform(auth(post("/mypage/coupons/$it/claim"), member, UserRole.USER)) }

        // then
        results.forEach {
            it.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_ISSUABLE"))
        }
        assertEquals(0, seed.count("select count(*) from user_coupons"))
    }

    @DisplayName("없는 쿠폰을 받으면 404 COUPON_NOT_FOUND 이다")
    @Test
    fun missingCoupon() {
        // given
        val member = seed.user()

        // when
        val result = mockMvc.perform(auth(post("/mypage/coupons/999999/claim"), member, UserRole.USER))

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_FOUND"))
    }

    @DisplayName("한 장이라도 나간 쿠폰은 할인 값을 못 바꾸고 이름과 총 발급 수 늘리기는 바꾼다")
    @Test
    fun policyLockedAfterIssue() {
        // given
        val admin = seed.user(role = "ADMIN")
        val created = create(admin)
        changeStatus(admin, created, "ACTIVE")
        mockMvc.perform(auth(post("/mypage/coupons/$created/claim"), seed.user(), UserRole.USER))

        // when
        val discount = mockMvc.perform(json(put("/admin/coupons/$created"), admin, UserRole.ADMIN, body(value = 5000)))
        val rename =
            mockMvc.perform(
                json(put("/admin/coupons/$created"), admin, UserRole.ADMIN, body(name = "새 이름", total = 200)),
            )

        // then
        discount.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_POLICY_LOCKED"))
        rename.andExpect(status().isOk).andExpect(jsonPath("$.totalLimit").value(200))
        assertEquals(3000, seed.count("select discount_value from coupons where id = ?", created))
        assertEquals(
            "새 이름",
            jdbcTemplate.queryForObject("select name from coupons where id = ?", String::class.java, created),
        )
    }

    @DisplayName("발급된 쿠폰의 총 발급 수를 줄이면 COUPON_POLICY_LOCKED 이다")
    @Test
    fun totalLimitCannotShrink() {
        // given
        val admin = seed.user(role = "ADMIN")
        val created = create(admin)
        changeStatus(admin, created, "ACTIVE")
        mockMvc.perform(auth(post("/mypage/coupons/$created/claim"), seed.user(), UserRole.USER))

        // when
        val result = mockMvc.perform(json(put("/admin/coupons/$created"), admin, UserRole.ADMIN, body(total = 50)))

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_POLICY_LOCKED"))
        assertEquals(100, seed.count("select total_limit from coupons where id = ?", created))
    }

    @DisplayName("ENDED 정의는 다시 ACTIVE 로 바꿀 수 없다")
    @Test
    fun endedIsFinal() {
        // given
        val admin = seed.user(role = "ADMIN")
        val created = create(admin)
        changeStatus(admin, created, "ENDED")

        // when
        val result = changeStatus(admin, created, "ACTIVE")

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_STATE_INVALID"))
        assertEquals(
            "ENDED",
            jdbcTemplate.queryForObject("select status from coupons where id = ?", String::class.java, created),
        )
    }

    @DisplayName("관리자 지정 발급은 없는 회원과 한도에 이른 회원을 건너뛰고 사유를 돌려준다")
    @Test
    fun adminBulkIssueSkips() {
        // given
        val admin = seed.user(role = "ADMIN")
        val coupon = seed.coupon(issueMode = "ADMIN", totalLimit = 2)
        val a = seed.user()
        val b = seed.user()
        val c = seed.user()
        val ids = listOf(a, a, MISSING_USER, b, c)

        // when
        val result =
            mockMvc.perform(
                json(post("/admin/coupons/$coupon/issues"), admin, UserRole.ADMIN, mapOf("userIds" to ids)),
            )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.requested").value(4))
            .andExpect(jsonPath("$.issued").value(2))
            .andExpect(jsonPath("$.skipped[0].reason").value("USER_NOT_FOUND"))
            .andExpect(jsonPath("$.skipped[1].reason").value("COUPON_SOLD_OUT"))
        assertEquals(2, seed.count("select issued_count from coupons where id = ?", coupon))
        assertEquals(1, seed.count("select count(*) from admin_audit_logs where action_code = 'COUPON_ISSUE'"))
    }

    @DisplayName("지정 발급 회원 수가 0명이거나 501명이면 COUPON_INVALID 이다")
    @Test
    fun bulkIssueSizeRange() {
        // given
        val admin = seed.user(role = "ADMIN")
        val coupon = seed.coupon(issueMode = "ADMIN")
        val tooMany = (1L..BULK_OVER).toList()

        // when
        val empty =
            mockMvc.perform(
                json(post("/admin/coupons/$coupon/issues"), admin, UserRole.ADMIN, mapOf("userIds" to listOf<Long>())),
            )
        val over =
            mockMvc.perform(
                json(post("/admin/coupons/$coupon/issues"), admin, UserRole.ADMIN, mapOf("userIds" to tooMany)),
            )

        // then
        empty.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COUPON_INVALID"))
        over.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COUPON_INVALID"))
        assertEquals(0, seed.count("select count(*) from user_coupons"))
    }

    @DisplayName("AVAILABLE 쿠폰 회수는 REVOKED 와 이력을 남기고 RESERVED 쿠폰 회수는 409 COUPON_NOT_REVOCABLE 이다")
    @Test
    fun revokeRules() {
        // given
        val admin = seed.user(role = "ADMIN")
        val coupon = seed.coupon(perUserLimit = 2)
        val member = seed.user()
        mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))
        mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))
        val (available, reserved) =
            jdbcTemplate.queryForList("select id from user_coupons order by issue_seq", Long::class.java)
        markReserved(reserved)

        // when
        val ok = mockMvc.perform(auth(post("/admin/coupons/user-coupons/$available/revoke"), admin, UserRole.ADMIN))
        val rejected =
            mockMvc.perform(auth(post("/admin/coupons/user-coupons/$reserved/revoke"), admin, UserRole.ADMIN))

        // then
        ok.andExpect(status().isOk).andExpect(jsonPath("$.status").value("REVOKED"))
        rejected.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_REVOCABLE"))
        assertEquals(1, seed.count("select count(*) from coupon_histories where event_type = 'REVOKED'"))
        assertEquals(1, seed.count("select count(*) from user_coupons where status = 'RESERVED'"))
    }

    @DisplayName("GraphQL 쿠폰 받기는 로그인이 필요하고 회원의 관리자 쿠폰 만들기는 거절되며 관리자는 만든다")
    @Test
    fun graphQlAuthorization() {
        // given
        val coupon = seed.coupon()
        val member = seed.user()
        val admin = seed.user(role = "ADMIN")
        val create = "mutation { createCoupon(input: ${graphQlInput()}) { id status } }"

        // when
        val anonymous = graphql("mutation { claimCoupon(couponId: \"$coupon\") { id } }", null)
        val claimed = graphql("mutation { claimCoupon(couponId: \"$coupon\") { status } }", member to UserRole.USER)
        val forbidden = graphql(create, member to UserRole.USER)
        val created = graphql(create, admin to UserRole.ADMIN)
        val mine = graphql("{ myCoupons { totalElements items { status } } }", member to UserRole.USER)

        // then
        assertEquals(
            "UNAUTHORIZED",
            anonymous.path("errors").path(0).path("extensions").path("classification").asString(),
        )
        assertEquals("AVAILABLE", claimed.path("data").path("claimCoupon").path("status").asString())
        assertEquals("FORBIDDEN", forbidden.path("errors").path(0).path("extensions").path("classification").asString())
        assertEquals("DRAFT", created.path("data").path("createCoupon").path("status").asString())
        assertEquals(1, mine.path("data").path("myCoupons").path("totalElements").asInt())
        assertEquals(1, seed.count("select count(*) from coupons where status = 'DRAFT'"))
    }

    @DisplayName("발급 기간 안이어도 사용 기한이 이미 지난 쿠폰은 받기와 관리자 발급 모두 409 COUPON_NOT_ISSUABLE 이고 발급 수는 0 이다")
    @Test
    fun expiredValidityIsNotIssuable() {
        // given
        val coupon = seed.coupon()
        jdbcTemplate.update(
            "update coupons set valid_days = null, valid_until = now() - interval '1 hour' where id = ?",
            coupon,
        )
        val member = seed.user()
        val admin = seed.user(role = "ADMIN")

        // when
        val claimed = mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))
        val issued =
            graphql(
                "mutation { issueCoupon(couponId: \"$coupon\", userIds: [\"$member\"]) { issued } }",
                admin to UserRole.ADMIN,
            )

        // then
        claimed.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_ISSUABLE"))
        assertEquals(0, issued.path("data").path("issueCoupon").path("issued").asInt())
        assertEquals(0, seed.count("select issued_count from coupons where id = ?", coupon))
        assertEquals(0, seed.count("select count(*) from user_coupons"))
    }

    @DisplayName("GraphQL 관리자 쿠폰 발급·회수·상태 변경·대조·불일치 조회는 회원이면 FORBIDDEN 이고 쿠폰 미리보기는 로그인이 필요하다")
    @Test
    fun graphQlAdminMutationsRejectMember() {
        // given
        val coupon = seed.coupon()
        val member = seed.user()
        mockMvc.perform(auth(post("/mypage/coupons/$coupon/claim"), member, UserRole.USER))
        val userCoupon = seed.count("select id from user_coupons").toLong()
        val asMember = member to UserRole.USER
        val adminOnly =
            listOf(
                "mutation { issueCoupon(couponId: \"$coupon\", userIds: [\"$member\"]) { issued } }",
                "mutation { revokeUserCoupon(userCouponId: \"$userCoupon\") { status } }",
                "mutation { changeCouponStatus(couponId: \"$coupon\", status: \"ENDED\") { status } }",
                "mutation { reconcileCoupons { reconciled } }",
                "{ adminCouponAnomalies { mismatched { userCouponId } } }",
            )

        // when
        val rejected = adminOnly.map { classification(graphql(it, asMember)) }
        val preview = graphql("{ reservationCouponPreview(productId: \"1\") { orderAmount } }", null)

        // then
        assertEquals(List(adminOnly.size) { "FORBIDDEN" }, rejected)
        assertEquals("UNAUTHORIZED", classification(preview))
        assertEquals(1, seed.count("select issued_count from coupons where id = ?", coupon))
        assertEquals(
            "ACTIVE",
            jdbcTemplate.queryForObject("select status from coupons where id = ?", String::class.java, coupon),
        )
        assertEquals(
            "AVAILABLE",
            jdbcTemplate.queryForObject("select status from user_coupons where id = ?", String::class.java, userCoupon),
        )
        assertEquals(0, seed.count("select count(*) from coupon_histories where event_type <> 'ISSUED'"))
    }

    @DisplayName("받을 수 있는 쿠폰 목록은 ACTIVE·회원 받기·기간 안 쿠폰만 보이고 받은 수를 함께 준다")
    @Test
    fun claimableList() {
        // given
        val member = seed.user()
        val open = seed.coupon(name = "열림")
        seed.coupon(status = "PAUSED", name = "멈춤")
        seed.coupon(issueMode = "ADMIN", name = "지정")
        mockMvc.perform(auth(post("/mypage/coupons/$open/claim"), member, UserRole.USER))

        // when
        val result = mockMvc.perform(auth(get("/mypage/coupons/claimable"), member, UserRole.USER))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].coupon.name").value("열림"))
            .andExpect(jsonPath("$[0].claimedCount").value(1))
    }

    private fun create(admin: Long): Long {
        val response =
            mockMvc
                .perform(json(post("/admin/coupons"), admin, UserRole.ADMIN, body()))
                .andExpect(status().isCreated)
                .andReturn()
                .response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun changeStatus(
        admin: Long,
        coupon: Long,
        next: String,
    ) = mockMvc.perform(json(patch("/admin/coupons/$coupon/status"), admin, UserRole.ADMIN, mapOf("status" to next)))

    private fun markReserved(userCoupon: Long) {
        jdbcTemplate.update("update user_coupons set status = 'RESERVED', payment_id = 1 where id = ?", userCoupon)
    }

    private fun body(
        name: String = "첫 예약 할인",
        value: Int = 3000,
        total: Int = 100,
    ): Map<String, Any?> =
        mapOf(
            "name" to name,
            "discountType" to "FIXED_AMOUNT",
            "discountValue" to value,
            "productScope" to "ALL",
            "issueMode" to "CLAIM",
            "issueStartsAt" to START.toString(),
            "issueEndsAt" to START.plusDays(30).toString(),
            "validDays" to DAYS,
            "perUserLimit" to 1,
            "totalLimit" to total,
        )

    private fun classification(response: JsonNode): String =
        response.path("errors").path(0).path("extensions").path("classification").asString()

    private fun graphQlInput(): String =
        "{ name: \"그래프 쿠폰\", discountType: \"PERCENT\", discountValue: 10, maxDiscountAmount: 5000, " +
            "productScope: \"ALL\", issueMode: \"CLAIM\", issueStartsAt: \"$START\", " +
            "issueEndsAt: \"${START.plusDays(30)}\", validDays: 7, perUserLimit: 1, totalLimit: 10 }"

    private fun auth(
        request: MockHttpServletRequestBuilder,
        userId: Long,
        role: UserRole,
    ): MockHttpServletRequestBuilder =
        request.header(HttpHeaders.AUTHORIZATION, "Bearer ${jwtProvider.generateToken(userId, role).accessToken}")

    private fun json(
        request: MockHttpServletRequestBuilder,
        userId: Long,
        role: UserRole,
        payload: Any,
    ): MockHttpServletRequestBuilder =
        auth(request, userId, role)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(payload))

    private fun graphql(
        query: String,
        caller: Pair<Long, UserRole>?,
    ): JsonNode {
        val base =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        val request = caller?.let { auth(base, it.first, it.second) } ?: base
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    companion object {
        private val START: LocalDateTime = LocalDateTime.now().minusDays(1).withNano(0)
        private const val DAYS = 7
        private const val MISSING_USER = 99_999_999L
        private const val BULK_OVER = 501L
    }
}
