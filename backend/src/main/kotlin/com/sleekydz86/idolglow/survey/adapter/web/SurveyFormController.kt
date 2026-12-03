package com.sleekydz86.idolglow.survey.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.survey.adapter.web.request.SubmitSurveyResponseRequest
import com.sleekydz86.idolglow.survey.adapter.web.request.toCommand
import com.sleekydz86.idolglow.survey.application.SurveyRecommendationService
import com.sleekydz86.idolglow.survey.application.UserSurveyFormService
import com.sleekydz86.idolglow.survey.domain.dto.SurveyFormResponse
import com.sleekydz86.idolglow.survey.domain.dto.SurveyParticipantCountResponse
import com.sleekydz86.idolglow.survey.domain.dto.SurveyRecommendationResponse
import com.sleekydz86.idolglow.survey.domain.dto.SurveySubmissionResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "설문", description = "사용자 설문 조회·제출·추천 API")
@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/survey-forms")
class SurveyFormController(
    private val userSurveyFormService: UserSurveyFormService,
    private val surveyRecommendationService: SurveyRecommendationService,
) {
    @Operation(summary = "현재 설문 조회")
    @GetMapping("/current")
    fun findCurrent(): ResponseEntity<SurveyFormResponse> =
        userSurveyFormService
            .findCurrentForm()
            ?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.noContent().build()

    @Operation(summary = "현재 설문 참여자 수")
    @GetMapping("/current/participants")
    fun currentParticipants(): SurveyParticipantCountResponse =
        SurveyParticipantCountResponse(count = userSurveyFormService.countCurrentParticipants())

    @Operation(summary = "현재 설문 제출")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/current/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    fun submitCurrent(
        @LoginUser userId: Long,
        @Valid @RequestBody request: SubmitSurveyResponseRequest,
    ): ResponseEntity<SurveySubmissionResponse> =
        ResponseEntity
            .status(
                HttpStatus.CREATED,
            ).body(userSurveyFormService.submitCurrentForm(userId, request.toCommand()))

    @Operation(summary = "내 최신 제출 조회")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/current/submissions/me/latest")
    fun findMyLatest(
        @LoginUser userId: Long,
    ): ResponseEntity<SurveySubmissionResponse> =
        userSurveyFormService
            .findMyLatestSubmission(userId)
            ?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.noContent().build()

    @Operation(summary = "설문 기반 추천 생성 (LLM 문구는 뒤에서 만들고 llmPending으로 알림)")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/current/submissions/{submissionId}/recommendation")
    fun generateRecommendation(
        @LoginUser userId: Long,
        @PathVariable submissionId: Long,
        @RequestParam(defaultValue = "true") useLlm: Boolean,
    ): ResponseEntity<SurveyRecommendationResponse> =
        ResponseEntity.ok(
            surveyRecommendationService.generate(
                userId = userId,
                submissionId = submissionId,
                useLlm = useLlm,
            ),
        )

    @Operation(summary = "설문 기반 추천 조회 (LLM 문구가 준비되면 llmEnhanced=true)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/current/submissions/{submissionId}/recommendation")
    fun findRecommendation(
        @LoginUser userId: Long,
        @PathVariable submissionId: Long,
        @RequestParam(defaultValue = "true") useLlm: Boolean,
    ): ResponseEntity<SurveyRecommendationResponse> = generateRecommendation(userId, submissionId, useLlm)

    @Operation(summary = "내 최신 설문의 추천 조회 (제출 직후 LLM 문구를 미리 만들어 둠)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/current/submissions/me/latest/recommendation")
    fun findMyLatestRecommendation(
        @LoginUser userId: Long,
        @RequestParam(defaultValue = "true") useLlm: Boolean,
    ): ResponseEntity<SurveyRecommendationResponse> =
        surveyRecommendationService
            .generateLatest(userId, useLlm)
            ?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.noContent().build()
}
