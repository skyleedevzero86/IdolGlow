package com.sleekydz86.idolglow.mypage.adapter.graphql

import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlValue
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.glowcommunity.application.port.`in`.GlowCommunityPostQueryUseCase
import com.sleekydz86.idolglow.mypage.application.MyDashboardService
import com.sleekydz86.idolglow.notification.application.NotificationQueryService
import com.sleekydz86.idolglow.notification.application.dto.NotificationResponse
import com.sleekydz86.idolglow.payment.adapter.graphql.MyPaymentSummaryGraphQlResponse
import com.sleekydz86.idolglow.payment.application.MyPagePaymentService
import com.sleekydz86.idolglow.payment.application.TossBillingService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class MyDashboardGraphQlController(
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val myDashboardService: MyDashboardService,
    private val notificationQueryService: NotificationQueryService,
    private val contentCommentUseCase: ContentCommentUseCase,
    private val glowCommunityPostQueryUseCase: GlowCommunityPostQueryUseCase,
    private val tossBillingService: TossBillingService,
    private val myPagePaymentService: MyPagePaymentService,
) {
    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    fun myDashboard(): MyDashboardSource = MyDashboardSource(authenticatedUserIdResolver.resolveRequired())

    @SchemaMapping(typeName = TYPE, field = "unreadNotificationCount")
    fun unreadNotificationCount(source: MyDashboardSource): Int =
        notificationQueryService.countUnread(source.userId).count.toInt()

    @SchemaMapping(typeName = TYPE, field = "reportCount")
    fun reportCount(source: MyDashboardSource): Int = myDashboardService.summarize(source.userId).reportCount.toInt()

    @SchemaMapping(typeName = TYPE, field = "visitDays")
    fun visitDays(source: MyDashboardSource): Int = myDashboardService.summarize(source.userId).visitDays.toInt()

    @SchemaMapping(typeName = TYPE, field = "postCount")
    fun postCount(source: MyDashboardSource): Int =
        glowCommunityPostQueryUseCase.findMyPosts(source.userId, COUNT_ONLY).totalElements.toInt()

    @SchemaMapping(typeName = TYPE, field = "reviewCount")
    fun reviewCount(source: MyDashboardSource): Int =
        contentCommentUseCase.findMyReviews(source.userId, COUNT_ONLY).totalElements.toInt()

    @SchemaMapping(typeName = TYPE, field = "subscription")
    fun subscription(source: MyDashboardSource): MyDashboardSubscriptionGraphQlResponse? =
        tossBillingService.overview(source.userId).subscription?.let {
            MyDashboardSubscriptionGraphQlResponse(
                status = it.status.name,
                orderName = it.orderName,
                amount = it.amount.toString(),
                nextBillingAt = it.nextBillingAt.asGraphQlValue(),
            )
        }

    @SchemaMapping(typeName = TYPE, field = "payments")
    fun payments(
        source: MyDashboardSource,
        @Argument size: Int?,
    ): List<MyPaymentSummaryGraphQlResponse> =
        myPagePaymentService
            .findPayments(source.userId, (size ?: DEFAULT_PAYMENTS).coerceIn(1, MAX_PAYMENTS))
            .map(MyPaymentSummaryGraphQlResponse::from)

    @SchemaMapping(typeName = TYPE, field = "recentNotifications")
    fun recentNotifications(
        source: MyDashboardSource,
        @Argument size: Int?,
    ): List<DashboardNotificationGraphQlResponse> =
        notificationQueryService
            .findNotifications(source.userId)
            .take((size ?: DEFAULT_NOTIFICATIONS).coerceIn(1, MAX_NOTIFICATIONS))
            .map(DashboardNotificationGraphQlResponse::from)

    private companion object {
        const val TYPE = "MyDashboard"
        const val DEFAULT_PAYMENTS = 100
        const val MAX_PAYMENTS = 200
        const val DEFAULT_NOTIFICATIONS = 3
        const val MAX_NOTIFICATIONS = 20
        val COUNT_ONLY: OffsetPageRequest = OffsetPageRequest.of(0, 1)
    }
}

data class MyDashboardSource(
    val userId: Long,
)

data class MyDashboardSubscriptionGraphQlResponse(
    val status: String,
    val orderName: String,
    val amount: String,
    val nextBillingAt: String?,
)

data class DashboardNotificationGraphQlResponse(
    val id: String,
    val type: String,
    val title: String,
    val message: String,
    val link: String?,
    val readAt: String?,
    val createdAt: String?,
) {
    companion object {
        fun from(notification: NotificationResponse) =
            DashboardNotificationGraphQlResponse(
                id = notification.id.asGraphQlId(),
                type = notification.type.name,
                title = notification.title,
                message = notification.message,
                link = notification.link,
                readAt = notification.readAt.asGraphQlValue(),
                createdAt = notification.createdAt.asGraphQlValue(),
            )
    }
}
