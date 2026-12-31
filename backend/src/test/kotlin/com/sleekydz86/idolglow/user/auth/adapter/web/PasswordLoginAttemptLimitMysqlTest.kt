package com.sleekydz86.idolglow.user.auth.adapter.web

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("비밀번호 로그인 연속 실패 제한 MySQL")
class PasswordLoginAttemptLimitMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @DisplayName("MySQL 이 같은 이메일로 보는 악센트 표기로 바꿔 보내도 같은 계정으로 세어 429 다")
    @Test
    fun accentedSpellingDoesNotSplitTheCount() {
        // given
        val mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val suffix = UUID.randomUUID().toString().take(SUFFIX_LENGTH)
        val email = "fan$suffix@test.com"
        val accented = "f\u00e1n$suffix@test.com"
        val hash = passwordEncoder.encode(PASSWORD)
        userRepository.save(User(email = email, nickname = Nickname.of("fa$suffix"), passwordHash = hash))
        val failures = List(3) { mockMvc.login(email, WRONG) } + List(2) { mockMvc.login(accented, WRONG) }

        // when
        val status = mockMvc.login(accented, PASSWORD)

        // then
        assertEquals(List(5) { 401 }, failures)
        assertEquals(429, status)
    }

    private fun MockMvc.login(
        email: String,
        password: String,
    ): Int {
        val body = ObjectMapper().writeValueAsString(mapOf("email" to email, "password" to password))
        return perform(post("/auth/password/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
            .response
            .status
    }

    companion object {
        private const val SUFFIX_LENGTH = 8
        private const val PASSWORD = "ValidPass!2345"
        private const val WRONG = "WrongPass!2345"
    }
}
