package com.sleekydz86.idolglow.productpackage.reservation.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal

@DisplayName("예약 칸 조회의 회원가 안내")
class ReservationSlotMemberPricePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("C1 이용권이 없는 회원에게 낼 금액은 정가, 회원가는 정가의 90%를 원 단위로 반올림한 값이고 적용 표시는 거짓이다")
    @ParameterizedTest(name = "정가 {0} 회원가 {1}")
    @CsvSource("10000,9000", "12345,11111", "10005,9005", "10004,9004", "1,1")
    fun nonMemberSeesListPriceAndMemberPrice(
        listPrice: String,
        memberPrice: String,
    ) {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal(listPrice))
        val user = fixture.persistUser()

        // when
        val body = slots(slot.productId, user).get(0)

        // then
        assertEquals(0, BigDecimal(listPrice).compareTo(body.get("totalPrice").decimalValue()))
        assertEquals(0, BigDecimal(memberPrice).compareTo(body.get("memberPrice").decimalValue()))
        assertFalse(body.get("membershipApplied").asBoolean())
    }

    @DisplayName("C2 이용권이 살아 있는 회원에게 낼 금액은 회원가와 같고 적용 표시는 참이며 그 금액으로 예약이 된다")
    @Test
    fun memberSeesMemberPriceApplied() {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal("12345"))
        val member = fixture.persistUser()
        subscribe(member, TossBillingSubscriptionStatus.ACTIVE)

        // when
        val body = slots(slot.productId, member).get(0)
        val reserved =
            reservationCommandService.createReservation(
                CreateReservationCommand(
                    productId = slot.productId,
                    reservationSlotId = slot.slotId,
                    userId = member.id,
                    totalPrice = body.get("totalPrice").decimalValue(),
                ),
            )

        // then
        assertEquals(0, BigDecimal("11111").compareTo(body.get("totalPrice").decimalValue()))
        assertEquals(0, BigDecimal("11111").compareTo(body.get("memberPrice").decimalValue()))
        assertTrue(body.get("membershipApplied").asBoolean())
        assertEquals(0, BigDecimal("11111").compareTo(reserved.payment.amount))
    }

    @DisplayName("C3 일시 정지되거나 해지된 이용권은 회원가를 적용하지 않는다")
    @ParameterizedTest(name = "status={0}")
    @EnumSource(value = TossBillingSubscriptionStatus::class, names = ["PAUSED", "CANCELED"])
    fun inactiveSubscriptionGetsListPrice(status: TossBillingSubscriptionStatus) {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal("12345"))
        val user = fixture.persistUser()
        subscribe(user, status)

        // when
        val body = slots(slot.productId, user).get(0)

        // then
        assertEquals(0, BigDecimal("12345").compareTo(body.get("totalPrice").decimalValue()))
        assertEquals(0, BigDecimal("11111").compareTo(body.get("memberPrice").decimalValue()))
        assertFalse(body.get("membershipApplied").asBoolean())
    }

    @DisplayName("C4 GraphQL 조회도 같은 회원가와 적용 표시를 주고 로그인하지 않으면 UNAUTHORIZED 분류의 오류이다")
    @Test
    fun graphqlGivesSameValues() {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal("12345"))
        val guest = fixture.persistUser()
        val member = fixture.persistUser()
        subscribe(member, TossBillingSubscriptionStatus.ACTIVE)
        val query =
            """{ openReservationSlots(productId: "${slot.productId}") { totalPrice memberPrice membershipApplied } }"""

        // when
        val forGuest = graphql(query, guest).get("data").get("openReservationSlots").get(0)
        val forMember = graphql(query, member).get("data").get("openReservationSlots").get(0)
        val anonymous = graphql(query, null)

        // then
        assertEquals(listOf("12345", "11111"), listOf("totalPrice", "memberPrice").map { forGuest.get(it).asString() })
        assertFalse(forGuest.get("membershipApplied").asBoolean())
        assertEquals(listOf("11111", "11111"), listOf("totalPrice", "memberPrice").map { forMember.get(it).asString() })
        assertTrue(forMember.get("membershipApplied").asBoolean())
        val classification =
            anonymous
                .get("errors")
                .get(0)
                .get("extensions")
                .get("classification")
                .asString()
        assertEquals("UNAUTHORIZED", classification)
    }

    @DisplayName("C5 로그인하지 않으면 REST 조회는 401 이다")
    @Test
    fun anonymousRestIsUnauthorized() {
        // given
        val slot = fixture.persistOpenSlot()

        // when
        val response = mockMvc.perform(get("/products/${slot.productId}/reservation-slots"))

        // then
        response.andExpect(status().isUnauthorized)
    }

    private fun slots(
        productId: Long,
        user: User,
    ): JsonNode {
        val response = mockMvc.perform(get("/products/$productId/reservation-slots").auth(user))
        val content = response.andExpect(status().isOk).andReturn().response
        return objectMapper.readTree(content.contentAsString)
    }

    private fun subscribe(
        owner: User,
        status: TossBillingSubscriptionStatus,
    ) {
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = owner.id,
                    customerKey = "idolglow-user-${owner.id}",
                    billingKey = "bk-${owner.id}",
                    isDefault = true,
                ),
            )
        subscriptionRepository.save(
            TossBillingSubscription(
                userId = owner.id,
                billingMethod = method,
                orderName = "시험 이용권",
                amount = SUBSCRIPTION_AMOUNT,
                status = status,
                cycleMonths = 1,
            ),
        )
    }

    private fun MockHttpServletRequestBuilder.auth(user: User): MockHttpServletRequestBuilder =
        header(HttpHeaders.AUTHORIZATION, "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}")

    private fun graphql(
        query: String,
        user: User?,
    ): JsonNode {
        val builder =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { builder.auth(it) }
        val result = mockMvc.perform(builder)
        val mvcResult = result.andReturn()
        val finished = if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
        return objectMapper.readTree(finished.andReturn().response.contentAsString)
    }

    companion object {
        private const val SUBSCRIPTION_AMOUNT = 9900L
    }
}
