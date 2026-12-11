package com.sleekydz86.idolglow.payment.adapter.web

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.BillingDefaults
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("관리자 빌링 조회 API PostgreSQL")
class AdminBillingQueryApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("A1~A3 비로그인은 401, 회원은 403, 관리자는 200 이다")
    @Test
    fun adminOnly() {
        // given
        val seeded = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        val paths = listOf(LIST, "$LIST/${seeded.subscriptionId}")

        // when
        val results =
            paths.map { path ->
                Triple(
                    mockMvc.perform(get(path)),
                    mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.USER))),
                    mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN))),
                )
            }

        // then
        results.forEach { (anonymous, member, admin) ->
            anonymous.andExpect(status().isUnauthorized)
            member.andExpect(status().isForbidden)
            admin.andExpect(status().isOk)
        }
    }

    @DisplayName("L3·L4 상태와 검색어로 거르고 검색어는 대소문자를 가리지 않는다")
    @Test
    fun filtersByStatusAndKeyword() {
        // given
        val token = token()
        persistSubscription(token, TossBillingSubscriptionStatus.ACTIVE)
        persistSubscription(token, TossBillingSubscriptionStatus.PAUSED)
        persistSubscription(token, TossBillingSubscriptionStatus.CANCELED)

        // when
        val all = adminGet("$LIST?keyword=${token.uppercase()}")
        val paused = adminGet("$LIST?keyword=$token&status=PAUSED")

        // then
        all.andExpect(status().isOk).andExpect(jsonPath("$.totalElements").value(3))
        paused
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].status").value("PAUSED"))
    }

    @DisplayName("L4 검색어의 % 는 글자 그대로 찾고 공백만 있으면 거르지 않는다")
    @Test
    fun keywordEscapesAndTrims() {
        // given
        persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)

        // when
        val percent = adminSearch("%")
        val blank = totalOf(adminSearch("  "))
        val none = totalOf(adminGet(LIST))

        // then
        percent.andExpect(status().isOk).andExpect(jsonPath("$.totalElements").value(0))
        assertEquals(none, blank)
        assertTrue(none >= 1)
    }

    @DisplayName("L5·L6 최신 구독이 먼저 오고 쪽 크기 0·51 과 음수 쪽은 경계값으로 바뀐다")
    @Test
    fun ordersNewestFirstAndClampsPaging() {
        // given
        val token = token()
        persistSubscription(token, TossBillingSubscriptionStatus.ACTIVE)
        persistSubscription(token, TossBillingSubscriptionStatus.ACTIVE)
        val newest = persistSubscription(token, TossBillingSubscriptionStatus.ACTIVE)

        // when
        val sizeOne = adminGet("$LIST?keyword=$token&size=1")
        val sizeZero = adminGet("$LIST?keyword=$token&size=0&page=-1")
        val sizeFiftyOne = adminGet("$LIST?keyword=$token&size=51")
        val sizeFifty = adminGet("$LIST?keyword=$token&size=50")

        // then
        sizeOne
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].subscriptionId").value(newest.subscriptionId))
            .andExpect(jsonPath("$.totalPages").value(3))
        sizeZero.andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.page").value(0))
        sizeFiftyOne.andExpect(jsonPath("$.size").value(50))
        sizeFifty.andExpect(jsonPath("$.size").value(50)).andExpect(jsonPath("$.items.length()").value(3))
    }

    @DisplayName("D2·D3·D5·D6 상세는 회차·카드와 회차 상품명을 주되 비밀 값은 넣지 않고 카드는 끝 4자리만 준다")
    @Test
    fun detailHidesSecrets() {
        // given
        val seeded = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        persistCharge(seeded, receipt = TOSS_RECEIPT)

        // when
        val result = adminGet("$LIST/${seeded.subscriptionId}")

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.subscription.userId").value(seeded.userId))
            .andExpect(jsonPath("$.canScheduleCancel").value(true))
            .andExpect(jsonPath("$.charges[0].orderName").value(BillingDefaults.DEFAULT_ORDER_NAME))
            .andExpect(jsonPath("$.charges[0].cancelable").value(true))
            .andExpect(jsonPath("$.charges[0].retryable").value(false))
            .andExpect(jsonPath("$.cards[0].cardLast4").value("123*"))
        val body = result.andReturn().response.contentAsString
        listOf(BILLING_KEY, PAYMENT_KEY, "idolglow-user-", "billingKey", "paymentKey", "rawResponse", "customerKey")
            .forEach { secret -> assertFalse(body.contains(secret), "응답에 비밀 값이 있음: $secret") }
    }

    @DisplayName("D8 회원 행이 없는 구독도 목록과 상세에 나오고 닉네임·이메일은 null 이다")
    @Test
    fun subscriptionWithoutMemberStillShown() {
        // given
        val seeded = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        userJpaRepository.deleteById(seeded.userId)

        // when
        val detail = adminGet("$LIST/${seeded.subscriptionId}")
        val list = adminGet("$LIST?size=1")

        // then
        detail
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.subscription.subscriptionId").value(seeded.subscriptionId))
            .andExpect(jsonPath("$.subscription.nickname").value(nullValue()))
            .andExpect(jsonPath("$.subscription.email").value(nullValue()))
        list
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[0].subscriptionId").value(seeded.subscriptionId))
    }

    @DisplayName("D7 없는 구독은 404 와 errorCode 를 준다")
    @Test
    fun detailNotFound() {
        // when
        val result = adminGet("$LIST/999999999")

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_SUBSCRIPTION_NOT_FOUND"))
    }

    @DisplayName("V1·G20 토스 https 영수증 주소만 주고 없거나 다른 호스트면 404 다")
    @Test
    fun receiptOnlyTossHttps() {
        // given
        val seeded = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        val toss = persistCharge(seeded, receipt = TOSS_RECEIPT)
        val missing = persistCharge(seeded, receipt = null)
        val other = persistCharge(seeded, receipt = "https://evil.example.com/receipt")
        val plain = persistCharge(seeded, receipt = "http://dashboard.tosspayments.com/receipt")
        val lookalike = persistCharge(seeded, receipt = "https://tosspayments.com.evil.example/receipt")

        // when
        val ok = adminGet(receiptPath(seeded, toss))
        val rejected = listOf(missing, other, plain, lookalike).map { adminGet(receiptPath(seeded, it)) }

        // then
        ok.andExpect(status().isOk).andExpect(jsonPath("$.url").value(TOSS_RECEIPT))
        rejected.forEach {
            it
                .andExpect(status().isNotFound)
                .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_RECEIPT_NOT_FOUND"))
        }
    }

    @DisplayName("C6 다른 구독의 회차 영수증은 404 다")
    @Test
    fun receiptOfOtherSubscription() {
        // given
        val mine = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        val others = persistSubscription(token(), TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(others, receipt = TOSS_RECEIPT)

        // when
        val result = adminGet(receiptPath(mine, chargeId))

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_CHARGE_NOT_FOUND"))
    }

    private fun receiptPath(
        seeded: Seeded,
        chargeId: Long,
    ): String = "$LIST/${seeded.subscriptionId}/charges/$chargeId/receipt"

    private fun totalOf(result: ResultActions): Int =
        JsonPath.read(
            result
                .andExpect(status().isOk)
                .andReturn()
                .response.contentAsString,
            "$.totalElements",
        )

    private fun adminSearch(keyword: String): ResultActions =
        mockMvc.perform(get(LIST).param("keyword", keyword).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)))

    private fun adminGet(path: String): ResultActions =
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)))

    private fun bearer(role: UserRole): String =
        "Bearer ${jwtProvider.generateToken(fixture.persistUser().id, role).accessToken}"

    private fun token(): String =
        "b" +
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(7)

    private fun persistSubscription(
        token: String,
        status: TossBillingSubscriptionStatus,
    ): Seeded {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(4)
        val user = userJpaRepository.save(User(email = "$token$suffix@test.com", nickname = Nickname.of("n$suffix")))
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = BILLING_KEY + user.id,
                    cardCompany = "신한",
                    cardNumber = "43301234****123*",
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
                    status = status,
                    nextBillingAt = LocalDateTime.now().plusDays(20),
                ),
            )
        return Seeded(user.id, subscription.id, method)
    }

    private fun persistCharge(
        seeded: Seeded,
        receipt: String?,
    ): Long {
        val raw = receipt?.let { """{"status":"DONE","receipt":{"url":"$it"}}""" } ?: """{"status":"DONE"}"""
        val charge =
            TossBillingCharge(
                userId = seeded.userId,
                subscriptionId = seeded.subscriptionId,
                billingMethod = seeded.method,
                orderId = "sub-${seeded.subscriptionId}-${UUID.randomUUID()}",
                orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                amount = BillingDefaults.MONTHLY_AMOUNT,
            ).also { it.markDone(paymentKey = PAYMENT_KEY, raw = raw, approvedAt = LocalDateTime.now().minusDays(1)) }
        return chargeRepository.save(charge).id
    }

    private data class Seeded(
        val userId: Long,
        val subscriptionId: Long,
        val method: TossBillingMethod,
    )

    companion object {
        private const val LIST = "/admin/billing/subscriptions"
        private const val BILLING_KEY = "secret-billing-key-"
        private const val PAYMENT_KEY = "secret-payment-key"
        private const val TOSS_RECEIPT = "https://dashboard.tosspayments.com/receipt/redirection?transactionId=t1"
    }
}
