package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.wish.application.WishToggleService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("isAuthenticated()")
class WishMutationGraphQlController(
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val wishToggleService: WishToggleService,
) {
    @MutationMapping
    fun toggleWish(
        @Argument productId: String,
    ): WishToggleGraphQlResponse {
        val userId = authenticatedUserIdResolver.resolveRequired()
        val response =
            wishToggleService.toggleProduct(
                userId = userId,
                productId = productId.toGraphQlIdLong("productId"),
            )
        return WishToggleGraphQlResponse.from(response)
    }

    @MutationMapping
    fun toggleSlotWish(
        @Argument slotId: String,
    ): WishToggleGraphQlResponse =
        WishToggleGraphQlResponse.from(
            wishToggleService.toggleSlot(
                authenticatedUserIdResolver.resolveRequired(),
                slotId.toGraphQlIdLong("slotId"),
            ),
        )
}
