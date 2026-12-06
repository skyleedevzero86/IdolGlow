package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.payment.application.TossBillingService
import com.sleekydz86.idolglow.payment.application.dto.StartTossBillingSubscriptionRequest
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.review.application.ProductReviewCommandService
import com.sleekydz86.idolglow.review.application.dto.UpdateProductReviewCommand
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.infrastructure.ProductReviewJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper

@DisplayName("막힌 계정이 남은 로그인 토큰으로 하는 요청 막기")
class BlockedAccountLeftoverTokenPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var tossBillingService: TossBillingService

    @Autowired private lateinit var reviewCommandService: ProductReviewCommandService

    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var reviewJpaRepository: ProductReviewJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("T1 탈퇴·정지·거절 계정의 예약 생성은 그 상태의 오류로 거절되고 예약이 생기지 않는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("WITHDRAWN,ACCOUNT_WITHDRAWN", "SUSPENDED,ACCOUNT_SUSPENDED", "REJECTED,ACCOUNT_REJECTED")
    fun blockedAccountCannotReserve(
        accountStatus: String,
        errorCode: String,
    ) {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        moveStatus(user, accountStatus)

        // when
        val thrown = assertThrows(CustomException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertEquals(errorCode, thrown.getExceptionType().errorCode)
        assertEquals(0, count("select count(*) from reservations where reservation_slot_id = ?", slot.slotId))
    }

    @DisplayName("T2 탈퇴 전에 받은 토큰으로 예약 생성 REST 를 부르면 403 과 ACCOUNT_WITHDRAWN 이다")
    @Test
    fun leftoverTokenReservationIsForbidden() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val token = jwtProvider.generateToken(user.id, user.role).accessToken
        userWithdrawalService.withdraw(user.id)
        val body = """{"reservationSlotId":${slot.slotId},"totalPrice":${slot.totalPrice}}"""

        // when
        val response =
            mockMvc.perform(
                post("/products/${slot.productId}/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer $token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body),
            )

        // then
        response.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("ACCOUNT_WITHDRAWN"))
        assertEquals(0, count("select count(*) from reservations where reservation_slot_id = ?", slot.slotId))
    }

    @DisplayName("T3 탈퇴한 계정의 정기결제 시작은 ACCOUNT_WITHDRAWN 으로 거절되고 구독이 생기지 않는다")
    @Test
    fun withdrawnAccountCannotStartSubscription() {
        // given
        val user = fixture.persistUser()
        moveStatus(user, "WITHDRAWN")

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                tossBillingService.startSubscription(user.id, StartTossBillingSubscriptionRequest())
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(0, count("select count(*) from toss_billing_subscriptions where user_id = ?", user.id))
    }

    @DisplayName("T4 탈퇴한 뒤 자기 리뷰를 지우려 하면 거절되고 리뷰 수와 별점 합계가 한 번 더 줄지 않는다")
    @Test
    fun withdrawnAuthorCannotDeleteReview() {
        // given
        val leaver = fixture.persistUser()
        val stayer = fixture.persistUser()
        val product = productWithTwoReviews(leaver, stayer)
        val reviewId = reviewIdOf(product.id, leaver.id)
        userWithdrawalService.withdraw(leaver.id)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                reviewCommandService.deleteReview(product.id, reviewId, leaver.id)
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(1L to STAYER_RATING.toLong(), stored(product.id))
        assertEquals(1, count("select count(*) from product_reviews where id = ?", reviewId))
    }

    @DisplayName("T5 탈퇴한 뒤 자기 리뷰를 고치려 하면 거절되고 별점 합계와 리뷰 별점이 그대로다")
    @Test
    fun withdrawnAuthorCannotUpdateReview() {
        // given
        val leaver = fixture.persistUser()
        val stayer = fixture.persistUser()
        val product = productWithTwoReviews(leaver, stayer)
        val reviewId = reviewIdOf(product.id, leaver.id)
        userWithdrawalService.withdraw(leaver.id)
        val command = UpdateProductReviewCommand(product.id, reviewId, leaver.id, 1, "고친 리뷰 본문입니다")

        // when
        val thrown = assertThrows(CustomException::class.java) { reviewCommandService.updateReview(command) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(1L to STAYER_RATING.toLong(), stored(product.id))
        assertEquals(LEAVER_RATING, count("select rating from product_reviews where id = ?", reviewId))
    }

    @DisplayName("T6 탈퇴 전에 받은 토큰으로 GraphQL 예약 생성을 부르면 ACCOUNT_WITHDRAWN 오류이고 예약이 생기지 않는다")
    @Test
    fun leftoverTokenGraphQlReservationIsRejected() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val token = jwtProvider.generateToken(user.id, user.role).accessToken
        userWithdrawalService.withdraw(user.id)
        val input = """{reservationSlotId: "${slot.slotId}", totalPrice: "${slot.totalPrice}"}"""
        val mutation = """mutation { createReservation(productId: "${slot.productId}", input: $input) { id } }"""

        // when
        val errorCode = graphqlErrorCode(mutation, token)

        // then
        assertEquals("ACCOUNT_WITHDRAWN", errorCode)
        assertEquals(0, count("select count(*) from reservations where reservation_slot_id = ?", slot.slotId))
    }

    @DisplayName("T7 탈퇴 전에 받은 토큰으로 GraphQL 리뷰 삭제를 부르면 ACCOUNT_WITHDRAWN 오류이고 리뷰 수가 그대로다")
    @Test
    fun leftoverTokenGraphQlReviewDeleteIsRejected() {
        // given
        val leaver = fixture.persistUser()
        val stayer = fixture.persistUser()
        val product = productWithTwoReviews(leaver, stayer)
        val reviewId = reviewIdOf(product.id, leaver.id)
        val token = jwtProvider.generateToken(leaver.id, leaver.role).accessToken
        userWithdrawalService.withdraw(leaver.id)
        val mutation = """mutation { deleteProductReview(productId: "${product.id}", reviewId: "$reviewId") }"""

        // when
        val errorCode = graphqlErrorCode(mutation, token)

        // then
        assertEquals("ACCOUNT_WITHDRAWN", errorCode)
        assertEquals(1L to STAYER_RATING.toLong(), stored(product.id))
        assertEquals(1, count("select count(*) from product_reviews where id = ?", reviewId))
    }

    private fun graphqlErrorCode(
        mutation: String,
        token: String,
    ): String {
        val request =
            post("/graphql")
                .header(HttpHeaders.AUTHORIZATION, "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to mutation)))
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        val finished = if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
        val errors = objectMapper.readTree(finished.andReturn().response.contentAsString).get("errors")
        return errors
            .get(0)
            .get("extensions")
            .get("errorCode")
            .asString()
    }

    private fun productWithTwoReviews(
        leaver: User,
        stayer: User,
    ): Product {
        val product = productJpaRepository.saveAndFlush(Product(name = "남은 토큰 ${leaver.id}", description = "설명"))
        reviewJpaRepository.save(ProductReview.of(product, leaver.id, LEAVER_RATING, "첫 리뷰 본문입니다"))
        reviewJpaRepository.save(ProductReview.of(product, stayer.id, STAYER_RATING, "둘째 리뷰 본문입니다"))
        jdbcTemplate.update(
            "update products set review_count = 2, rating_sum = ? where id = ?",
            LEAVER_RATING + STAYER_RATING,
            product.id,
        )
        return product
    }

    private fun reviewIdOf(
        productId: Long,
        userId: Long,
    ): Long =
        jdbcTemplate.queryForObject(
            "select id from product_reviews where product_id = ? and user_id = ?",
            Long::class.java,
            productId,
            userId,
        )!!

    private fun stored(productId: Long): Pair<Long, Long> =
        jdbcTemplate.queryForObject(
            "select review_count, rating_sum from products where id = ?",
            { row, _ -> row.getLong(1) to row.getLong(2) },
            productId,
        )!!

    private fun moveStatus(
        user: User,
        accountStatus: String,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", accountStatus, user.id)
    }

    private fun count(
        sql: String,
        id: Long,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, id)!!

    companion object {
        private const val LEAVER_RATING = 5
        private const val STAYER_RATING = 4
    }
}
