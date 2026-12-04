package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.wish.application.WishGalleryService
import com.sleekydz86.idolglow.wish.application.WishQueryService
import com.sleekydz86.idolglow.wish.application.WishStatusService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("isAuthenticated()")
class WishGraphQlController(
    private val wishQueryService: WishQueryService,
    private val wishGalleryService: WishGalleryService,
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val wishStatusService: WishStatusService,
) {
    @QueryMapping
    fun wishes(
        @Argument lastWishId: String?,
        @Argument size: Int?,
    ): List<WishProductGraphQlResponse> =
        wishQueryService
            .findWishedProductByNoOffset(
                userId = authenticatedUserIdResolver.resolveRequired(),
                lastWishId = lastWishId?.takeIf { it.isNotBlank() }?.toGraphQlIdLong("lastWishId"),
                size = (size ?: 20).coerceIn(1, 50),
            ).map(WishProductGraphQlResponse::from)

    @QueryMapping
    fun wishGallery(
        @Argument page: Int?,
        @Argument size: Int?,
    ): WishGalleryPageGraphQlResponse =
        WishGalleryPageGraphQlResponse.from(
            wishGalleryService.page(authenticatedUserIdResolver.resolveRequired(), page ?: 0, size ?: DEFAULT_SIZE),
        )

    @QueryMapping
    fun wishStatus(
        @Argument productId: String,
    ): WishStatusGraphQlResponse =
        WishStatusGraphQlResponse.from(
            wishGalleryService.status(
                authenticatedUserIdResolver.resolveRequired(),
                productId.toGraphQlIdLong("productId"),
            ),
        )

    @QueryMapping
    fun wishStatuses(
        @Argument productIds: List<String>?,
        @Argument eventKeys: List<String>?,
        @Argument luckyDrawIds: List<String>?,
    ): WishStatusesGraphQlResponse =
        WishStatusesGraphQlResponse.from(
            wishStatusService.statuses(
                authenticatedUserIdResolver.resolveRequired(),
                productIds.orEmpty().map { it.toGraphQlIdLong("productIds") },
                eventKeys.orEmpty(),
                luckyDrawIds.orEmpty().map { it.toGraphQlIdLong("luckyDrawIds") },
            ),
        )

    private companion object {
        const val DEFAULT_SIZE = 12
    }
}
