package com.sleekydz86.idolglow.payment.adapter.graphql

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.AdminBillingControlService
import com.sleekydz86.idolglow.payment.application.BillingDefaults
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.productpackage.admin.infrastructure.AdminAuditLogRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("관리자 빌링 GraphQL PostgreSQL")
class AdminBillingGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired private lateinit var auditRepository: AdminAuditLogRepository

    private val objectMapper = ObjectMapper()
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("A4 조회는 비로그인·회원이면 오류이고 데이터를 주지 않는다")
    @Test
    fun queriesAdminOnly() {
        // given
        val seeded = persistSubscription()
        val queries =
            listOf(
                "{ adminBillingSubscriptions { totalElements } }",
                "{ adminBillingSubscription(id: \"${seeded.subscriptionId}\") { canScheduleCancel } }",
            )

        // when
        val results = queries.flatMap { query -> listOf(graphql(query, null), graphql(query, UserRole.USER)) }

        // then
        results.forEach { result ->
            result.andExpect(jsonPath("$.errors").exists())
            val body = result.andReturn().response.contentAsString
            assertFalse(body.contains("totalElements") || body.contains("canScheduleCancel"), body)
        }
    }

    @DisplayName("A4 변경은 비로그인·회원이면 오류이고 구독 상태와 행동 기록이 그대로다")
    @Test
    fun mutationsAdminOnly() {
        // given
        val seeded = persistSubscription()
        val mutation = scheduleCancelMutation(seeded, "해지")

        // when
        val anonymous = graphql(mutation, null)
        val member = graphql(mutation, UserRole.USER)

        // then
        listOf(anonymous, member).forEach { it.andExpect(jsonPath("$.errors").exists()) }
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
        assertEquals(0, auditCount(seeded))
    }

    @DisplayName("관리자 목록은 REST 와 같은 결과를 준다")
    @Test
    fun listMatchesRest() {
        // given
        val token =
            "g" +
                UUID
                    .randomUUID()
                    .toString()
                    .replace("-", "")
                    .take(7)
        persistSubscription(token)
        val newest = persistSubscription(token)

        // when
        val graph =
            graphql(
                "{ adminBillingSubscriptions(keyword: \"$token\") { totalElements items { subscriptionId } } }",
                UserRole.ADMIN,
            )
        val rest =
            mockMvc
                .perform(
                    get("/admin/billing/subscriptions")
                        .param("keyword", token)
                        .header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)),
                ).andReturn()
                .response.contentAsString

        // then
        val restTotal = JsonPath.read<Int>(rest, "$.totalElements")
        graph
            .andExpect(jsonPath("$.data.adminBillingSubscriptions.totalElements").value(restTotal))
            .andExpect(
                jsonPath("$.data.adminBillingSubscriptions.items[0].subscriptionId")
                    .value(newest.subscriptionId.toString()),
            )
    }

    @DisplayName("관리자 해지 예약 변경은 상태를 바꾸고 기록을 남기며 회차 상품명을 주고 비밀 값을 주지 않는다")
    @Test
    fun scheduleCancelMutation() {
        // given
        val seeded = persistSubscription()
        persistCharge(seeded)

        // when
        val result = graphql(scheduleCancelMutation(seeded, "고객 요청"), UserRole.ADMIN)

        // then
        result
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.adminScheduleBillingCancel.resultStatus").value("CANCEL_SCHEDULED"))
            .andExpect(jsonPath("$.data.adminScheduleBillingCancel.detail.charges[0].cancelable").value(true))
            .andExpect(
                jsonPath("$.data.adminScheduleBillingCancel.detail.charges[0].orderName")
                    .value(BillingDefaults.DEFAULT_ORDER_NAME),
            )
        assertEquals(TossBillingSubscriptionStatus.CANCEL_SCHEDULED, subscription(seeded).status)
        assertEquals(1, auditCount(seeded))
        val body = result.andReturn().response.contentAsString
        listOf(PAYMENT_KEY, "paymentKey", "customerKey", "billingKey").forEach { assertFalse(body.contains(it), it) }
    }

    @DisplayName("관리자 변경도 사유 검사를 따른다")
    @Test
    fun mutationValidatesReason() {
        // given
        val seeded = persistSubscription()

        // when
        val result = graphql(scheduleCancelMutation(seeded, "   "), UserRole.ADMIN)

        // then
        result.andExpect(jsonPath("$.errors").exists())
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
        assertEquals(0, auditCount(seeded))
    }

    private fun scheduleCancelMutation(
        seeded: Seeded,
        reason: String,
    ): String =
        "mutation { adminScheduleBillingCancel(subscriptionId: \"${seeded.subscriptionId}\", reason: \"$reason\") " +
            "{ resultStatus detail { charges { cancelable orderName } } } }"

    private fun graphql(
        query: String,
        role: UserRole?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        role?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun bearer(role: UserRole): String =
        "Bearer ${jwtProvider.generateToken(fixture.persistUser().id, role).accessToken}"

    private fun auditCount(seeded: Seeded): Int =
        auditRepository.findAll().count {
            it.targetType == AdminBillingControlService.TARGET_TYPE && it.targetId == seeded.subscriptionId
        }

    private fun subscription(seeded: Seeded): TossBillingSubscription =
        subscriptionRepository.findById(seeded.subscriptionId).orElseThrow()

    private fun persistSubscription(token: String = "g" + UUID.randomUUID().toString().take(7)): Seeded {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(4)
        val user = userJpaRepository.save(User(email = "$token$suffix@test.com", nickname = Nickname.of("g$suffix")))
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = "bk-$suffix",
                    isDefault = true,
                ),
            )
        val subscription =
            subscriptionRepository.save(
                TossBillingSubscription(
                    userId = user.id,
                    billingMethod = method,
                    orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                    amount = BillingDefaults.MONTHLY_AMOUNT,
                    nextBillingAt = LocalDateTime.now().plusDays(20),
                ),
            )
        return Seeded(user.id, subscription.id, method)
    }

    private fun persistCharge(seeded: Seeded) {
        val charge =
            TossBillingCharge(
                userId = seeded.userId,
                subscriptionId = seeded.subscriptionId,
                billingMethod = seeded.method,
                orderId = "sub-${seeded.subscriptionId}-${UUID.randomUUID()}",
                orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                amount = BillingDefaults.MONTHLY_AMOUNT,
            ).also { it.markDone(paymentKey = PAYMENT_KEY, raw = null, approvedAt = LocalDateTime.now().minusDays(1)) }
        chargeRepository.save(charge)
    }

    private data class Seeded(
        val userId: Long,
        val subscriptionId: Long,
        val method: TossBillingMethod,
    )

    companion object {
        private const val PAYMENT_KEY = "pay-graphql-secret"
    }
}
