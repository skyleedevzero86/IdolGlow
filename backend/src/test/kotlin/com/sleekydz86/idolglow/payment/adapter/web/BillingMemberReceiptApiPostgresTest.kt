package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.BillingDefaults
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("회원 이용권 회차 영수증 API PostgreSQL")
class BillingMemberReceiptApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    @DisplayName("M1·M2 본인 회차는 200 과 토스 영수증 주소를 준다")
    fun ownChargeReturnsReceipt() {
        // given
        val owner = member()
        val chargeId = persistCharge(owner, TOSS_RECEIPT, done = true)

        // when
        val result = receipt(chargeId, owner)

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.url").value(TOSS_RECEIPT))
    }

    @Test
    @DisplayName("M1 비로그인은 401 이다")
    fun anonymousIsRejected() {
        // given
        val chargeId = persistCharge(member(), TOSS_RECEIPT, done = true)

        // when
        val result = mockMvc.perform(get(path(chargeId)))

        // then
        result.andExpect(status().isUnauthorized)
    }

    @Test
    @DisplayName("M3 남의 회차는 없는 회차와 같이 404 BILLING_CHARGE_NOT_FOUND 다")
    fun otherMembersChargeLooksMissing() {
        // given
        val chargeId = persistCharge(member(), TOSS_RECEIPT, done = true)

        // when
        val others = receipt(chargeId, member())
        val missing = receipt(Long.MAX_VALUE, member())

        // then
        others.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("BILLING_CHARGE_NOT_FOUND"))
        missing.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("BILLING_CHARGE_NOT_FOUND"))
    }

    @Test
    @DisplayName("M4 결제가 끝나지 않은 회차는 404 BILLING_RECEIPT_NOT_FOUND 다")
    fun pendingChargeHasNoReceipt() {
        // given
        val owner = member()
        val chargeId = persistCharge(owner, TOSS_RECEIPT, done = false)

        // when
        val result = receipt(chargeId, owner)

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("BILLING_RECEIPT_NOT_FOUND"))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "https://evil.example.com/receipt",
            "http://dashboard.tosspayments.com/receipt",
            "https://tosspayments.com.evil.example/receipt",
            "",
        ],
    )
    @DisplayName("M5·M6 토스 https 주소가 아니거나 주소가 없으면 404 BILLING_RECEIPT_NOT_FOUND 다")
    fun nonTossReceiptIsRejected(url: String) {
        // given
        val owner = member()
        val chargeId = persistCharge(owner, url.ifEmpty { null }, done = true)

        // when
        val result = receipt(chargeId, owner)

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("BILLING_RECEIPT_NOT_FOUND"))
    }

    @Test
    @DisplayName("M8 내 이용권 화면 회차에는 receiptAvailable 이 상태대로 나온다")
    fun overviewMarksReceiptAvailable() {
        // given
        val owner = member()
        val done = persistCharge(owner, TOSS_RECEIPT, done = true)
        val pending = persistCharge(owner, TOSS_RECEIPT, done = false)

        // when
        val result =
            mockMvc.perform(get("/payments/toss/billing/overview").header(HttpHeaders.AUTHORIZATION, bearer(owner)))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.charges[?(@.id == $done)].receiptAvailable").value(true))
            .andExpect(jsonPath("$.charges[?(@.id == $pending)].receiptAvailable").value(false))
    }

    @Test
    @DisplayName("M7 GraphQL 은 본인 회차만 주소를 주고 남의 회차·비로그인은 거절한다")
    fun graphQlFollowsSameRules() {
        // given
        val owner = member()
        val chargeId = persistCharge(owner, TOSS_RECEIPT, done = true)
        val query = "{ myBillingChargeReceipt(chargeId: \"$chargeId\") { url } }"

        // when
        val mine = graphql(query, owner)
        val others = graphql(query, member())
        val anonymous = graphql(query, null)

        // then
        mine.andExpect(jsonPath("$.data.myBillingChargeReceipt.url").value(TOSS_RECEIPT))
        others.andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.errors").isNotEmpty)
        anonymous.andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.errors").isNotEmpty)
    }

    private fun receipt(
        chargeId: Long,
        user: User,
    ): ResultActions = mockMvc.perform(get(path(chargeId)).header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun path(chargeId: Long): String = "/payments/toss/billing/charges/$chargeId/receipt"

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun member(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "rc$suffix@test.com", nickname = Nickname.of("c$suffix"), role = UserRole.USER)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private fun persistCharge(
        owner: User,
        receipt: String?,
        done: Boolean,
    ): Long {
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = owner.id,
                    customerKey = "idolglow-user-${owner.id}",
                    billingKey = "receipt-billing-key-${UUID.randomUUID()}",
                    cardCompany = "신한",
                    cardNumber = "43301234****123*",
                    isDefault = true,
                ),
            )
        val raw = receipt?.let { """{"status":"DONE","receipt":{"url":"$it"}}""" } ?: """{"status":"DONE"}"""
        val charge =
            TossBillingCharge(
                userId = owner.id,
                subscriptionId = null,
                billingMethod = method,
                orderId = "rc-${UUID.randomUUID()}",
                orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                amount = BillingDefaults.MONTHLY_AMOUNT,
            )
        if (done) {
            val approvedAt = LocalDateTime.now().minusDays(1)
            charge.markDone(paymentKey = "receipt-payment-key", raw = raw, approvedAt = approvedAt)
        } else {
            charge.rawResponse = raw
        }
        return chargeRepository.save(charge).id
    }

    companion object {
        private const val TOSS_RECEIPT = "https://dashboard.tosspayments.com/receipt/redirection?transactionId=m1"
    }
}
