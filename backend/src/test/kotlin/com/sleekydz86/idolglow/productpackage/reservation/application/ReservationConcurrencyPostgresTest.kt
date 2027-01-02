package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.productpackage.reservation.support.ReservationConcurrencyContract
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("같은 회원과 서로 다른 회원의 동시 예약 (PostgreSQL)")
class ReservationConcurrencyPostgresTest :
    PostgresIntegrationTest(),
    ReservationConcurrencyContract {
    @Autowired override lateinit var fixture: PostgresReservationFixture

    @Autowired override lateinit var service: ReservationCommandService

    @Autowired override lateinit var jdbc: JdbcTemplate
}
