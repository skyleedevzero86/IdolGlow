package com.sleekydz86.idolglow.global.config

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("시험용 로그인 주소")
class TestLoginPathClosedPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
    }

    @DisplayName("로그인하지 않은 조회 요청은 시험용 로그인 주소에서 401 로 막힌다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["/auth/test", "/auth/test/login", "/auth/test/signup"])
    fun anonymousGetIsRejected(path: String) {
        // given
        val request = get(path)

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isUnauthorized)
    }

    @DisplayName("로그인하지 않은 로그인 요청은 시험용 로그인 주소에서 401 로 막힌다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["/auth/test/login", "/auth/test/signup"])
    fun anonymousPostIsRejected(path: String) {
        // given
        val request = post(path).contentType(MediaType.APPLICATION_JSON).content("""{"email":"someone@example.com"}""")

        // when
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isUnauthorized)
    }
}
