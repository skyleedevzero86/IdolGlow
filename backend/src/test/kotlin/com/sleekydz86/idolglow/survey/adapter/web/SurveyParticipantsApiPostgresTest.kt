package com.sleekydz86.idolglow.survey.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.survey.domain.SurveyForm
import com.sleekydz86.idolglow.survey.domain.SurveySubmission
import com.sleekydz86.idolglow.survey.infrastructure.SurveyFormJpaRepository
import com.sleekydz86.idolglow.survey.infrastructure.SurveySubmissionJpaRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@DisplayName("설문 참여자 목록 API PostgreSQL")
class SurveyParticipantsApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var formRepository: SurveyFormJpaRepository

    @Autowired private lateinit var submissionRepository: SurveySubmissionJpaRepository

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("P1 비로그인은 401, 회원은 403, 관리자는 200 이다")
    @Test
    fun adminOnly() {
        // given
        val form = formRepository.saveAndFlush(SurveyForm(title = "참여자 권한 설문"))
        val path = "/admin/survey-forms/${form.id}/participants"

        // when
        val anonymous = mockMvc.perform(get(path))
        val member = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.USER)))
        val admin = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        admin.andExpect(status().isOk).andExpect(jsonPath("$.totalElements").value(0))
    }

    @DisplayName("P2·P4 같은 회원의 두 번 제출은 두 줄로 최신부터 나오고 다른 설문 제출은 섞이지 않는다")
    @Test
    fun listsNewestFirstForThisFormOnly() {
        // given
        val form = formRepository.saveAndFlush(SurveyForm(title = "참여자 목록 설문"))
        val other = formRepository.saveAndFlush(SurveyForm(title = "다른 설문"))
        val fan = fixture.persistUser()
        val first = submit(form, fan)
        val second = submit(form, fan)
        submit(other, fixture.persistUser())

        // when
        val result =
            mockMvc.perform(
                get("/admin/survey-forms/${form.id}/participants")
                    .header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)),
            )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.items[0].submissionId").value(second.id))
            .andExpect(jsonPath("$.items[1].submissionId").value(first.id))
            .andExpect(jsonPath("$.items[0].userId").value(fan.id))
            .andExpect(jsonPath("$.items[0].loginId").value(fan.email))
            .andExpect(jsonPath("$.items[0].accessLabel").value("웹로그인"))
            .andExpect(jsonPath("$.items[0].name").value(fan.nickname.value))
    }

    @DisplayName("P5 size 1 이면 한 줄과 다음 쪽이 있고, size 0 은 1 로, 51 은 50 으로 자른다")
    @Test
    fun pageSizeBoundary() {
        // given
        val form = formRepository.saveAndFlush(SurveyForm(title = "참여자 쪽 설문"))
        repeat(2) { submit(form, fixture.persistUser()) }
        val admin = bearer(UserRole.ADMIN)
        val path = "/admin/survey-forms/${form.id}/participants"

        // when
        val one = mockMvc.perform(get(path).param("size", "1").header(HttpHeaders.AUTHORIZATION, admin))
        val zero = mockMvc.perform(get(path).param("size", "0").header(HttpHeaders.AUTHORIZATION, admin))
        val big = mockMvc.perform(get(path).param("size", "51").header(HttpHeaders.AUTHORIZATION, admin))

        // then
        one.andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.hasNext").value(true))
        zero.andExpect(jsonPath("$.size").value(1))
        big.andExpect(jsonPath("$.size").value(50))
    }

    @DisplayName("P4 없는 설문은 404 다")
    @Test
    fun missingForm() {
        // when
        val result =
            mockMvc.perform(
                get("/admin/survey-forms/987654321/participants")
                    .header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)),
            )

        // then
        result.andExpect(status().isNotFound)
    }

    @DisplayName("P6 GraphQL 은 관리자에게 REST 와 같은 참여자를 주고 회원에게는 오류다")
    @Test
    fun graphqlParity() {
        // given
        val form = formRepository.saveAndFlush(SurveyForm(title = "참여자 GraphQL 설문"))
        val saved = submit(form, fixture.persistUser())
        val body =
            """{"query":"{ adminSurveyParticipants(formId: \"${form.id}\") """ +
                """{ totalElements items { submissionId } } }"}"""

        // when
        val admin = graphql(body, bearer(UserRole.ADMIN))
        val member = graphql(body, bearer(UserRole.USER))

        // then
        admin
            .andExpect(jsonPath("$.data.adminSurveyParticipants.totalElements").value(1))
            .andExpect(jsonPath("$.data.adminSurveyParticipants.items[0].submissionId").value(saved.id.toString()))
        member.andExpect(jsonPath("$.errors").exists())
    }

    private fun graphql(
        body: String,
        bearer: String,
    ) = mockMvc
        .perform(
            post("/graphql")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body),
        ).let { result ->
            val mvcResult = result.andReturn()
            if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
        }

    private fun submit(
        form: SurveyForm,
        user: User,
    ): SurveySubmission = submissionRepository.saveAndFlush(SurveySubmission(form = form, user = user))

    private fun bearer(role: UserRole): String =
        "Bearer ${jwtProvider.generateToken(fixture.persistUser().id, role).accessToken}"
}
