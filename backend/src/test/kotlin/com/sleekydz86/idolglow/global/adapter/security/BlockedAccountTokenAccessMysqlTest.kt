package com.sleekydz86.idolglow.global.adapter.security

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("막힌 계정의 남은 로그인 토큰은 보호된 요청을 통과하지 못한다 MySQL")
class BlockedAccountTokenAccessMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("탈퇴·정지·거절된 회원이 남은 토큰으로 알림 수를 조회하면 403 과 그 상태의 오류 코드다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("WITHDRAWN,ACCOUNT_WITHDRAWN", "SUSPENDED,ACCOUNT_SUSPENDED", "REJECTED,ACCOUNT_REJECTED")
    fun blockedAccountIsForbidden(
        accountStatus: String,
        errorCode: String,
    ) {
        // given
        val mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val user = fixture.persistUser()
        val token = jwtProvider.generateToken(user.id, user.role).accessToken
        jdbcTemplate.update("update users set account_status = ? where id = ?", accountStatus, user.id)

        // when
        val result =
            mockMvc.perform(get("/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, "Bearer $token"))

        // then
        result.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value(errorCode))
    }
}
