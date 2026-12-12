package com.sleekydz86.idolglow.survey.application

import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.productpackage.attraction.application.port.out.TourAttractionQueryPort
import com.sleekydz86.idolglow.productpackage.attraction.domain.TourAttraction
import com.sleekydz86.idolglow.productpackage.discovery.application.ProductDiscoveryService
import com.sleekydz86.idolglow.productpackage.discovery.infrastructure.ProductDiscoveryQueryRepository
import com.sleekydz86.idolglow.survey.domain.SurveySubmission
import com.sleekydz86.idolglow.survey.infrastructure.SurveyLlmRecommendationStore
import com.sleekydz86.idolglow.survey.infrastructure.SurveySubmissionJpaRepository
import com.sleekydz86.idolglow.user.user.domain.UserSurveyRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

@DisplayName("설문 추천 기본 문장과 응답 요약")
class SurveyRecommendationFallbackTextTest {
    private val submissions = mockk<SurveySubmissionJpaRepository>()
    private val discoveryRepository = mockk<ProductDiscoveryQueryRepository>(relaxed = true)
    private val userSurveys = mockk<UserSurveyRepository>()
    private val images = mockk<AggregateImageQueryService>(relaxed = true)
    private val tourAttractions = mockk<TourAttractionQueryPort>()
    private val store = mockk<SurveyLlmRecommendationStore>(relaxed = true)
    private val discovery = ProductDiscoveryService(discoveryRepository, userSurveys, images)
    private val service = SurveyRecommendationService(submissions, discovery, tourAttractions, store)

    private val palace =
        TourAttraction("A1", "경복궁", 1, "서울", 11110, "종로구", "관광지", "역사관광지", 1, null, null, "202611")

    @BeforeEach
    fun setUp() {
        every { userSurveys.findByUserId(any()) } returns null
        every { tourAttractions.fetchAreaBasedAttractions(any(), any(), any(), any()) } returns listOf(palace)
    }

    private fun generate(submission: SurveySubmission) =
        submission.also { every { submissions.findByIdAndUserId(it.id, USER_ID) } returns it }
            .let { service.generate(USER_ID, it.id, useLlm = false) }

    @Test
    @DisplayName("응답이 없으면 응답 요약은 빈 목록이고 기존 한국어 기본 문장 네 가지는 그대로다")
    fun emptyAnswersKeepKoreanFallback() {
        // given
        val submission = SurveyFormFixtures().build()

        // when
        val response = generate(submission)

        // then
        assertFalse(response.llmEnhanced)
        assertEquals(emptyList<String>(), response.answerHighlights)
        assertEquals("설문 기반 서울 추천 코스", response.title)
        assertEquals("응답 취향과 관광 데이터 기반 맞춤 제안", response.subtitle)
        assertEquals("설문 응답을 기반으로 서울 인기 관광지와 상품을 조합한 추천 코스를 구성했습니다.", response.narrative)
        assertEquals("경복궁은(는) 최근 인기 상위 관광지로 여행 동선에 넣기 좋습니다.", response.attractions.single().reason)
    }

    @Test
    @DisplayName("응답 요약은 답 순서대로 담기고 근거 문장은 앞 3개를 이어 만든다")
    fun highlightsFollowAnswerOrder() {
        // given
        val submission =
            SurveyFormFixtures()
                .text(null, "  성수동  ")
                .choice(null, "카페", "사진")
                .text(null, "東京から来ました")
                .text(null, "想去首尔塔")
                .build()

        // when
        val response = generate(submission)

        // then
        assertEquals(listOf("성수동", "카페, 사진", "東京から来ました", "想去首尔塔"), response.answerHighlights)
        assertEquals("설문 기반 성수동 추천 코스", response.title)
        assertEquals("설문 응답(성수동 / 카페, 사진 / 東京から来ました)을 반영해 관광지 동선과 상품 구성을 추천합니다.", response.narrative)
        assertEquals("응답 취향과 관광 데이터 기반 맞춤 제안", response.subtitle)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("destinationBoundaries")
    @DisplayName("제목의 목적지는 첫 응답 요약의 앞 20 UTF-16 코드 단위다")
    fun destinationTakesTwentyCodeUnits(
        label: String,
        firstAnswer: String,
        expectedDestination: String,
    ) {
        // given
        val submission = SurveyFormFixtures().text(null, firstAnswer).build()

        // when
        val response = generate(submission)

        // then
        assertEquals(listOf(firstAnswer), response.answerHighlights)
        assertEquals("설문 기반 $expectedDestination 추천 코스", response.title, label)
    }

    companion object {
        private const val USER_ID = 1L

        @JvmStatic
        fun destinationBoundaries(): Stream<Arguments> =
            Stream.of(
                Arguments.of("한글 20자는 그대로", "가".repeat(20), "가".repeat(20)),
                Arguments.of("한글 21자는 20자", "가".repeat(21), "가".repeat(20)),
                Arguments.of("일본어 21자는 20자", "あ".repeat(21), "あ".repeat(20)),
                Arguments.of("중국어 21자는 20자", "中".repeat(21), "中".repeat(20)),
                Arguments.of("U+00A0 이 낀 21자는 20자", "가 ".repeat(10) + "끝", "가 ".repeat(10)),
                Arguments.of("이모지가 19·20번째 단위에 걸치면 앞 반쪽만 남는다", "가".repeat(19) + "😀끝", "가".repeat(19) + "\uD83D"),
            )
    }
}
