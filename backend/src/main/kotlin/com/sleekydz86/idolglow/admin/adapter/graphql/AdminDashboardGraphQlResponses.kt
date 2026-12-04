package com.sleekydz86.idolglow.admin.adapter.graphql

import com.sleekydz86.idolglow.admin.application.dto.AdminDashboardSummary
import com.sleekydz86.idolglow.admin.application.dto.AdminRecentMember
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.glowcommunity.application.dto.GlowCommunityReportedPostResult
import com.sleekydz86.idolglow.servermetric.application.dto.ServerMetricTrend
import com.sleekydz86.idolglow.subscription.application.dto.SubscriptionOverviewResult
import com.sleekydz86.idolglow.survey.domain.dto.SurveyFormSummaryResponse

data class AdminDashboardSummaryGraphQlResponse(
    val members: Members,
    val visitors: Visitors,
    val revenue: Revenue,
) {
    data class Members(
        val total: Int,
        val joinedToday: Int,
        val joinedLast7Days: Int,
    )

    data class Visitors(
        val today: Int,
        val newToday: Int,
        val daily: List<Daily>,
    )

    data class Daily(
        val date: String,
        val visitors: Int,
        val newVisitors: Int,
    )

    data class Revenue(
        val thisMonthNetAmount: String,
        val billingMonthlyAmount: String,
        val expectedMonthlyAmount: String,
        val activeBillingCount: Int,
    )

    companion object {
        fun from(summary: AdminDashboardSummary) =
            AdminDashboardSummaryGraphQlResponse(
                members =
                    Members(
                        total = summary.members.total.toInt(),
                        joinedToday = summary.members.joinedToday.toInt(),
                        joinedLast7Days = summary.members.joinedLast7Days.toInt(),
                    ),
                visitors =
                    Visitors(
                        today = summary.visitors.today.toInt(),
                        newToday = summary.visitors.newToday.toInt(),
                        daily =
                            summary.visitors.daily.map {
                                Daily(it.date.toString(), it.visitors.toInt(), it.newVisitors.toInt())
                            },
                    ),
                revenue =
                    Revenue(
                        thisMonthNetAmount = summary.revenue.thisMonthNetAmount.toString(),
                        billingMonthlyAmount = summary.revenue.billingMonthlyAmount.toString(),
                        expectedMonthlyAmount = summary.revenue.expectedMonthlyAmount.toString(),
                        activeBillingCount = summary.revenue.activeBillingCount.toInt(),
                    ),
            )
    }
}

data class AdminDashboardServerMetricsGraphQlResponse(
    val hours: Int,
    val availabilityPercent: Double?,
    val successRatePercent: Double?,
    val averageResponseMs: Int?,
    val points: List<Point>,
) {
    data class Point(
        val measuredAt: String,
        val overallStatus: String,
        val dbResponseMs: Int?,
    )

    companion object {
        fun from(trend: ServerMetricTrend) =
            AdminDashboardServerMetricsGraphQlResponse(
                hours = trend.hours,
                availabilityPercent = trend.availabilityPercent,
                successRatePercent = trend.successRatePercent,
                averageResponseMs = trend.averageResponseMs?.toInt(),
                points =
                    trend.points.map {
                        Point(it.measuredAt.toString(), it.overallStatus, it.dbResponseMs?.toInt())
                    },
            )
    }
}

data class AdminDashboardSubscriptionsGraphQlResponse(
    val totalSubscribers: Int,
    val totalActive: Int,
    val totalDispatches: Int,
    val activeScheduleCount: Int,
    val newsletterSubscriberCount: Int,
    val issueSubscriberCount: Int,
) {
    companion object {
        fun from(overview: SubscriptionOverviewResult) =
            AdminDashboardSubscriptionsGraphQlResponse(
                totalSubscribers = overview.totalSubscribers.toInt(),
                totalActive = overview.totalActive.toInt(),
                totalDispatches = overview.totalDispatches.toInt(),
                activeScheduleCount = overview.schedules.count { it.active },
                newsletterSubscriberCount = overview.newsletterSubscriberCount.toInt(),
                issueSubscriberCount = overview.issueSubscriberCount.toInt(),
            )
    }
}

data class AdminDashboardRecentMemberGraphQlResponse(
    val userId: String,
    val nickname: String,
    val profileImageUrl: String?,
    val joinedAt: String,
) {
    companion object {
        fun from(member: AdminRecentMember) =
            AdminDashboardRecentMemberGraphQlResponse(
                userId = member.userId.asGraphQlId(),
                nickname = member.nickname,
                profileImageUrl = member.profileImageUrl,
                joinedAt = member.joinedAt.toString(),
            )
    }
}

data class AdminDashboardSurveyFormGraphQlResponse(
    val id: String,
    val title: String,
    val status: String,
    val primaryCategory: String,
    val primaryCategoryLabel: String,
    val questionCount: Int,
    val createdAt: String?,
    val updatedAt: String?,
) {
    companion object {
        fun from(form: SurveyFormSummaryResponse) =
            AdminDashboardSurveyFormGraphQlResponse(
                id = form.id.asGraphQlId(),
                title = form.title,
                status = form.status.name,
                primaryCategory = form.primaryCategory.name,
                primaryCategoryLabel = form.primaryCategoryLabel,
                questionCount = form.questionCount,
                createdAt = form.createdAt.asGraphQlValue(),
                updatedAt = form.updatedAt.asGraphQlValue(),
            )
    }
}

data class AdminDashboardReportedPostGraphQlResponse(
    val postId: String,
    val title: String,
    val authorName: String,
    val reportCount: Int,
    val blinded: Boolean,
    val lastReportedAt: String?,
) {
    companion object {
        fun from(post: GlowCommunityReportedPostResult) =
            AdminDashboardReportedPostGraphQlResponse(
                postId = post.postId.asGraphQlId(),
                title = post.title,
                authorName = post.authorName,
                reportCount = post.reportCount.toInt(),
                blinded = post.blinded,
                lastReportedAt = post.lastReportedAt.asGraphQlValue(),
            )
    }
}
