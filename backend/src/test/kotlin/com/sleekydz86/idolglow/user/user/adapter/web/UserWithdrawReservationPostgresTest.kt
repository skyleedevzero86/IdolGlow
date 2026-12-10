package com.sleekydz86.idolglow.user.user.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate

@DisplayName("남은 예약과 본인 탈퇴")
class UserWithdrawReservationPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var fixture: PostgresReservationFixture

    @Autowired
    private lateinit var reservationRepository: ReservationRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
    }

    private fun userWithReservation(status: String): Long {
        val user = fixture.persistUser()
        fixture.createReservation(user.id, fixture.persistOpenSlot())
        jdbcTemplate.update("update reservations set status = ? where user_id = ?", status, user.id)
        return user.id
    }

    @DisplayName("G1 결제 대기와 확정 예약만 앞으로 이용할 예약으로 센다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource("PENDING,true", "BOOKED,true", "COMPLETED,false", "CANCELED,false", "PREBOOK,false")
    fun onlyPendingAndBookedCount(
        status: String,
        expected: Boolean,
    ) {
        // given
        val userId = userWithReservation(status)

        // when
        val exists = reservationRepository.existsUpcomingByUserId(userId, LocalDate.now())

        // then
        assertEquals(expected, exists)
    }

    @DisplayName("G1 이용일이 기준일과 같으면 세고 기준일보다 앞이면 세지 않는다")
    @Test
    fun visitDateBoundaryIsInclusive() {
        // given
        val userId = userWithReservation("BOOKED")
        val visitDate = LocalDate.now().plusDays(SLOT_DAYS_AHEAD)

        // when
        val onVisitDate = reservationRepository.existsUpcomingByUserId(userId, visitDate)
        val dayAfter = reservationRepository.existsUpcomingByUserId(userId, visitDate.plusDays(1))

        // then
        assertTrue(onVisitDate)
        assertFalse(dayAfter)
    }

    @DisplayName("G1 다른 회원의 예약은 세지 않는다")
    @Test
    fun otherUsersReservationDoesNotCount() {
        // given
        userWithReservation("BOOKED")
        val other = fixture.persistUser()

        // when
        val exists = reservationRepository.existsUpcomingByUserId(other.id, LocalDate.now())

        // then
        assertFalse(exists)
    }

    @DisplayName("W7 확정 예약이 남은 회원의 탈퇴는 409 WITHDRAW_BLOCKED_BY_RESERVATION 이고 상태는 그대로다")
    @Test
    fun withdrawIsBlockedByUpcomingReservation() {
        // given
        val userId = userWithReservation("BOOKED")
        val user = requireNotNull(userRepository.findById(userId))
        val token = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

        // when
        val result = mockMvc.perform(post("/users/withdraw").header(HttpHeaders.AUTHORIZATION, token))

        // then
        result.andExpect(jsonPath("$.errorCode").value("WITHDRAW_BLOCKED_BY_RESERVATION"))
        assertEquals(CONFLICT, result.andReturn().response.status)
        assertEquals(UserAccountStatus.APPROVED, userRepository.findById(userId)?.accountStatus)
    }

    companion object {
        private const val SLOT_DAYS_AHEAD = 3L
        private const val CONFLICT = 409
    }
}
