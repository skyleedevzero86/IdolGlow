package com.sleekydz86.idolglow.glowfeed.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedUserIdResolver
import com.sleekydz86.idolglow.glowfeed.application.dto.MyLikedItemResult
import com.sleekydz86.idolglow.glowfeed.application.port.`in`.MyLikesQueryUseCase
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("isAuthenticated()")
class MyLikesGraphQlController(
    private val authenticatedUserIdResolver: AuthenticatedUserIdResolver,
    private val myLikesQueryUseCase: MyLikesQueryUseCase,
) {
    @QueryMapping
    fun myLikes(): List<MyLikedItemResult> =
        myLikesQueryUseCase.findMyLikes(authenticatedUserIdResolver.resolveRequired())
}
