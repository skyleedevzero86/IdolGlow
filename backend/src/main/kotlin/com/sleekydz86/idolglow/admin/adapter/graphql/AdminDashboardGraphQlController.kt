package com.sleekydz86.idolglow.admin.adapter.graphql

import com.sleekydz86.idolglow.admin.application.AdminDashboardService
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.glowcommunity.application.port.`in`.GlowCommunityAdminUseCase
import com.sleekydz86.idolglow.payment.adapter.graphql.AdminPaymentChartsGraphQlResponse
import com.sleekydz86.idolglow.payment.adapter.graphql.AdminPaymentOverviewGraphQlResponse
import com.sleekydz86.idolglow.payment.application.AdminPaymentService
import com.sleekydz86.idolglow.subscription.application.port.`in`.SubscriptionAdminUseCase
import com.sleekydz86.idolglow.survey.application.AdminSurveyFormService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class AdminDashboardGraphQlController(
    private val adminDashboardService: AdminDashboardService,
    private val adminPaymentService: AdminPaymentService,
    private val subscriptionAdminUseCase: SubscriptionAdminUseCase,
    private val adminSurveyFormService: AdminSurveyFormService,
    private val glowCommunityAdminUseCase: GlowCommunityAdminUseCase,
) {
    @QueryMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun adminDashboard(): AdminDashboardSource = AdminDashboardSource

    @SchemaMapping(typeName = TYPE, field = "summary")
    fun summary(): AdminDashboardSummaryGraphQlResponse =
        AdminDashboardSummaryGraphQlResponse.from(adminDashboardService.summarize())

    @SchemaMapping(typeName = TYPE, field = "serverMetrics")
    fun serverMetrics(
        @Argument hours: Int?,
    ): AdminDashboardServerMetricsGraphQlResponse =
        AdminDashboardServerMetricsGraphQlResponse.from(adminDashboardService.serverMetrics(hours))

    @SchemaMapping(typeName = TYPE, field = "paymentOverview")
    fun paymentOverview(): AdminPaymentOverviewGraphQlResponse =
        AdminPaymentOverviewGraphQlResponse.from(adminPaymentService.overview(null, null, null))

    @SchemaMapping(typeName = TYPE, field = "paymentCharts")
    fun paymentCharts(): AdminPaymentChartsGraphQlResponse =
        AdminPaymentChartsGraphQlResponse.from(adminPaymentService.charts(null, null, null))

    @SchemaMapping(typeName = TYPE, field = "subscriptions")
    fun subscriptions(): AdminDashboardSubscriptionsGraphQlResponse =
        AdminDashboardSubscriptionsGraphQlResponse.from(subscriptionAdminUseCase.findOverview(1, 1, 1, 1))

    @SchemaMapping(typeName = TYPE, field = "recentMembers")
    fun recentMembers(
        @Argument limit: Int?,
    ): List<AdminDashboardRecentMemberGraphQlResponse> =
        adminDashboardService.recentMembers(limit).map(AdminDashboardRecentMemberGraphQlResponse::from)

    @SchemaMapping(typeName = TYPE, field = "surveyForms")
    fun surveyForms(
        @Argument size: Int?,
    ): List<AdminDashboardSurveyFormGraphQlResponse> =
        adminSurveyFormService
            .listPage(null, null, null, null, 1, size ?: DEFAULT_SURVEY_SIZE)
            .content
            .map(AdminDashboardSurveyFormGraphQlResponse::from)

    @SchemaMapping(typeName = TYPE, field = "reportedPosts")
    fun reportedPosts(
        @Argument size: Int?,
    ): List<AdminDashboardReportedPostGraphQlResponse> =
        glowCommunityAdminUseCase
            .findReportedPosts(OffsetPageRequest.of(0, size ?: DEFAULT_REPORT_SIZE))
            .items
            .map(AdminDashboardReportedPostGraphQlResponse::from)

    private companion object {
        const val TYPE = "AdminDashboard"
        const val DEFAULT_SURVEY_SIZE = 3
        const val DEFAULT_REPORT_SIZE = 20
    }
}

object AdminDashboardSource
