package com.sleekydz86.idolglow.review.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.payment.application.ReservationPaymentService
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate

@DisplayName("상품 상세 리뷰 쓰기 REST")
class ProductReviewWriteApiPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @Autowired
    private lateinit var fixture: PostgresReservationFixture

    @Autowired
    private lateinit var reservationPaymentService: ReservationPaymentService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("R17 어제 방문한 예약은 내 예약 목록에 COMPLETED 로 나오고 request 조각으로 보낸 리뷰가 201 로 저장된다")
    @Test
    fun visitedReservationCanBeReviewed() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))

        // when
        val bookings = mockMvc.perform(get("/mypage/bookings").header(HttpHeaders.AUTHORIZATION, bearer(booked.user)))
        val created = mockMvc.perform(write(booked, booked.reservationId, RATING, MULTILINGUAL))

        // then
        bookings
            .andExpect(status().isOk)
            .andExpect(jsonPath("\$[0].reservationId").value(booked.reservationId))
            .andExpect(jsonPath("\$[0].productId").value(booked.productId))
            .andExpect(jsonPath("\$[0].status").value("COMPLETED"))
        created
            .andExpect(status().isCreated)
            .andExpect(jsonPath("\$.userId").value(booked.user.id))
            .andExpect(jsonPath("\$.rating").value(RATING))
            .andExpect(jsonPath("\$.content").value(MULTILINGUAL))
        assertEquals(listOf(RATING to MULTILINGUAL), savedReviews(booked.user.id))
    }

    @DisplayName("R17 R27 오늘 방문하는 예약으로 쓰면 400 과 오류 코드 PRODUCT_REVIEW_BEFORE_VISIT 로 거절하고 저장하지 않는다")
    @Test
    fun todaysVisitIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today())

        // when
        val result = mockMvc.perform(write(booked, booked.reservationId, RATING, "오늘 방문"))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("PRODUCT_REVIEW_BEFORE_VISIT"))
            .andExpect(jsonPath("\$.message").value("방문일 이후에만 리뷰를 작성할 수 있습니다."))
        assertEquals(emptyList<Pair<Int, String>>(), savedReviews(booked.user.id))
    }

    @DisplayName("R16 R27 같은 상품에 두 번째 리뷰를 쓰면 400 과 오류 코드 PRODUCT_REVIEW_ALREADY_WRITTEN 으로 거절하고 첫 리뷰만 남는다")
    @Test
    fun secondReviewIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))
        mockMvc.perform(write(booked, booked.reservationId, RATING, "첫 리뷰")).andExpect(status().isCreated)

        // when
        val result = mockMvc.perform(write(booked, booked.reservationId, 1, "둘째 리뷰"))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("PRODUCT_REVIEW_ALREADY_WRITTEN"))
            .andExpect(jsonPath("\$.message").value("이 상품에는 이미 리뷰를 작성했습니다."))
        assertEquals(listOf(RATING to "첫 리뷰"), savedReviews(booked.user.id))
    }

    @DisplayName("R10 R12 점수나 내용 하나만 범위를 벗어나면 400 과 오류 코드 BAD_REQUEST 로 거절하고 저장하지 않는다")
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidInputs")
    fun invalidInputIsRejected(
        label: String,
        rating: Int,
        content: String,
    ) {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))

        // when
        val result = mockMvc.perform(write(booked, booked.reservationId, rating, content))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("\$.errorCode").value("BAD_REQUEST"))
        assertEquals(emptyList<Pair<Int, String>>(), savedReviews(booked.user.id), label)
    }

    @DisplayName("R10 R12 점수 1 과 5, 이모지를 넣어 UTF-16 길이가 정확히 2000 인 내용은 받는다")
    @ParameterizedTest(name = "점수 {0}")
    @MethodSource("boundaryRatings")
    fun boundaryInputIsAccepted(rating: Int) {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))

        // when
        val result = mockMvc.perform(write(booked, booked.reservationId, rating, LENGTH_2000))

        // then
        result.andExpect(status().isCreated)
        assertEquals(listOf(rating to LENGTH_2000), savedReviews(booked.user.id))
    }

    @DisplayName("R14 로그인하지 않고 쓰면 401 로 거절하고 저장하지 않는다")
    @Test
    fun anonymousIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))

        // when
        val result = mockMvc.perform(write(null, booked.productId, booked.reservationId, RATING, "비로그인"))

        // then
        result.andExpect(status().isUnauthorized)
        assertEquals(0, reviewCountOf(booked.productId))
    }

    @DisplayName("R27 다른 상품의 예약 번호로 쓰면 400 과 오류 코드 PRODUCT_REVIEW_RESERVATION_MISMATCH 로 거절하고 저장하지 않는다")
    @Test
    fun otherProductsReservationIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))
        val otherProductId = fixture.persistOpenSlot().productId

        // when
        val result = mockMvc.perform(write(booked.user, otherProductId, booked.reservationId, RATING, "다른 상품"))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("PRODUCT_REVIEW_RESERVATION_MISMATCH"))
            .andExpect(jsonPath("\$.message").value("예약이 해당 상품과 일치하지 않습니다."))
        assertEquals(0, reviewCountOf(otherProductId))
    }

    @DisplayName("R27 취소된 예약으로 쓰면 400 과 오류 코드 PRODUCT_REVIEW_RESERVATION_NOT_BOOKED 로 거절하고 저장하지 않는다")
    @Test
    fun canceledReservationIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))
        jdbcTemplate.update("update reservations set status = 'CANCELED' where id = ?", booked.reservationId)

        // when
        val result = mockMvc.perform(write(booked, booked.reservationId, RATING, "취소한 예약"))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("PRODUCT_REVIEW_RESERVATION_NOT_BOOKED"))
            .andExpect(jsonPath("\$.message").value("확정된 예약만 리뷰를 작성할 수 있습니다."))
        assertEquals(emptyList<Pair<Int, String>>(), savedReviews(booked.user.id))
    }

    @DisplayName("다른 회원의 예약 번호로 쓰면 400 과 오류 코드 BAD_REQUEST 로 거절하고 저장하지 않는다")
    @Test
    fun othersReservationIsRejected() {
        // given
        val booked = bookedReservation(visitDate = today().minusDays(1))
        val stranger = fixture.persistUser()

        // when
        val result = mockMvc.perform(write(stranger, booked.productId, booked.reservationId, RATING, "남의 예약"))

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("\$.message").value("본인 예약만 처리할 수 있습니다."))
        assertEquals(0, reviewCountOf(booked.productId))
    }

    private fun write(
        booked: Booked,
        reservationId: Long,
        rating: Int,
        content: String,
    ) = write(booked.user, booked.productId, reservationId, rating, content)

    private fun write(
        user: User?,
        productId: Long,
        reservationId: Long,
        rating: Int,
        content: String,
    ) = multipart("/products/$productId/reviews")
        .file(requestPart(mapOf("reservationId" to reservationId, "rating" to rating, "content" to content)))
        .apply { user?.let { header(HttpHeaders.AUTHORIZATION, bearer(it)) } }

    private fun requestPart(body: Map<String, Any>): MockMultipartFile =
        MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, objectMapper.writeValueAsBytes(body))

    private fun bookedReservation(visitDate: LocalDate): Booked {
        val user = fixture.persistUser()
        val slot = fixture.persistOpenSlot()
        val created = fixture.createReservation(user.id, slot)
        reservationPaymentService.handlePaymentSucceeded(created.payment.paymentReference)
        jdbcTemplate.update("update reservations set visit_date = ? where id = ?", visitDate, created.id)
        return Booked(user, slot.productId, created.id)
    }

    private fun savedReviews(userId: Long): List<Pair<Int, String>> =
        jdbcTemplate.query(
            "select rating, content from product_reviews where user_id = ? order by id",
            { row, _ -> row.getInt(1) to row.getString(2) },
            userId,
        )

    private fun reviewCountOf(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from product_reviews where product_id = ?",
            Int::class.java,
            productId,
        )!!

    private fun today(): LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private data class Booked(
        val user: User,
        val productId: Long,
        val reservationId: Long,
    )

    companion object {
        private const val RATING = 4
        private const val CONTENT_MAX = 2000
        private const val MULTILINGUAL = "좋았어요 😀 テスト 测试 İ"
        private val LENGTH_2000 = "가".repeat(CONTENT_MAX - 2) + "😀"

        @JvmStatic
        fun invalidInputs(): List<Arguments> =
            listOf(
                Arguments.of("점수 0", 0, "내용"),
                Arguments.of("점수 6", 6, "내용"),
                Arguments.of("공백만 있는 내용", 4, "   "),
                Arguments.of("U+00A0 만 있는 내용", 4, "  "),
                Arguments.of("이모지로 길이 2001", 4, "가".repeat(CONTENT_MAX - 1) + "😀"),
            )

        @JvmStatic
        fun boundaryRatings(): List<Int> = listOf(1, 5)
    }
}
