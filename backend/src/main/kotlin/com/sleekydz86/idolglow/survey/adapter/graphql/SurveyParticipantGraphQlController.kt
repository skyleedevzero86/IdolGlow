package com.sleekydz86.idolglow.survey.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.survey.application.SurveyFormStatisticsService
import com.sleekydz86.idolglow.survey.domain.dto.SurveyParticipantResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class SurveyParticipantGraphQlController(
    private val surveyFormStatisticsService: SurveyFormStatisticsService,
) {
    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminSurveyParticipants(
        @Argument formId: String,
        @Argument page: Int?,
        @Argument size: Int?,
    ): SurveyParticipantPageGraphQlResponse {
        val request = OffsetPageRequest.of(page ?: 0, size ?: OffsetPageRequest.DEFAULT_SIZE)
        val result = surveyFormStatisticsService.participants(formId.toGraphQlIdLong("formId"), request)
        return SurveyParticipantPageGraphQlResponse(
            items = result.items.map(SurveyParticipantGraphQlResponse::from),
            page = result.page,
            size = result.size,
            totalElements = result.totalElements.toInt(),
            totalPages = result.totalPages,
            hasNext = result.hasNext,
        )
    }
}

data class SurveyParticipantPageGraphQlResponse(
    val items: List<SurveyParticipantGraphQlResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Int,
    val totalPages: Int,
    val hasNext: Boolean,
)

data class SurveyParticipantGraphQlResponse(
    val submissionId: String,
    val userId: String,
    val name: String,
    val accessLabel: String,
    val loginId: String,
    val submittedAt: String?,
) {
    companion object {
        fun from(participant: SurveyParticipantResponse) =
            SurveyParticipantGraphQlResponse(
                submissionId = participant.submissionId.asGraphQlId(),
                userId = participant.userId.asGraphQlId(),
                name = participant.name,
                accessLabel = participant.accessLabel,
                loginId = participant.loginId,
                submittedAt = participant.submittedAt.asGraphQlValue(),
            )
    }
}
