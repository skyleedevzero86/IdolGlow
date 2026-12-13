package com.sleekydz86.idolglow.survey.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.global.adapter.resolver.LoginUserArgumentResolver
import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.productpackage.attraction.application.port.out.TourAttractionQueryPort
import com.sleekydz86.idolglow.productpackage.discovery.application.ProductDiscoveryService
import com.sleekydz86.idolglow.productpackage.discovery.infrastructure.ProductDiscoveryQueryRepository
import com.sleekydz86.idolglow.survey.application.SurveyFormFixtures
import com.sleekydz86.idolglow.survey.application.SurveyRecommendationService
import com.sleekydz86.idolglow.survey.application.UserSurveyFormService
import com.sleekydz86.idolglow.survey.infrastructure.SurveyLlmRecommendationStore
import com.sleekydz86.idolglow.survey.infrastructure.SurveySubmissionJpaRepository
import com.sleekydz86.idolglow.user.user.domain.UserSurveyRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

@DisplayName("설문 추천 API 응답의 응답 요약 칸")
class SurveyRecommendationApiTest {
    private val submissions = mockk<SurveySubmissionJpaRepository>()
    private val userSurveys = mockk<UserSurveyRepository>()
    private val tourAttractions = mockk<TourAttractionQueryPort>()
    private val discovery =
        ProductDiscoveryService(
            mockk<ProductDiscoveryQueryRepository>(relaxed = true),
            userSurveys,
            mockk<AggregateImageQueryService>(relaxed = true),
        )
    private val service =
        SurveyRecommendationService(
            submissions,
            discovery,
            tourAttractions,
            mockk<SurveyLlmRecommendationStore>(relaxed = true),
        )
    private val userIdResolver = mockk<AuthenticatedUserIdResolver>()
    private val mockMvc: MockMvc =
        MockMvcBuilders
            .standaloneSetup(SurveyFormController(mockk<UserSurveyFormService>(), service))
            .setCustomArgumentResolvers(LoginUserArgumentResolver(userIdResolver))
            .setControllerAdvice(GlobalExceptionAdvice())
            .build()

    @Test
    @DisplayName("AI 를 쓰지 않은 추천 응답 JSON 에 answerHighlights 가 답 순서대로 나가고 기존 한국어 칸은 그대로다")
    fun recommendationJsonCarriesAnswerHighlights() {
        // given
        val submission = SurveyFormFixtures().text(null, "성수동").choice(null, "카페", "사진").build()
        every { userIdResolver.resolveRequired() } returns USER_ID
        every { submissions.findByIdAndUserId(submission.id, USER_ID) } returns submission
        every { userSurveys.findByUserId(USER_ID) } returns null
        every { tourAttractions.fetchAreaBasedAttractions(any(), any(), any(), any()) } returns emptyList()

        // when
        val result =
            mockMvc.perform(
                get("/survey-forms/current/submissions/${submission.id}/recommendation").param("useLlm", "false"),
            )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.llmEnhanced").value(false))
            .andExpect(jsonPath("$.answerHighlights.length()").value(2))
            .andExpect(jsonPath("$.answerHighlights[0]").value("성수동"))
            .andExpect(jsonPath("$.answerHighlights[1]").value("카페, 사진"))
            .andExpect(jsonPath("$.title").value("설문 기반 성수동 추천 코스"))
            .andExpect(jsonPath("$.subtitle").value("응답 취향과 관광 데이터 기반 맞춤 제안"))
            .andExpect(jsonPath("$.narrative").value("설문 응답(성수동 / 카페, 사진)을 반영해 관광지 동선과 상품 구성을 추천합니다."))
    }

    companion object {
        private const val USER_ID = 1L
    }
}
