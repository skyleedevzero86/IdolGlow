package com.sleekydz86.idolglow.productpackage.wishcategory.adapter.graphql

import com.sleekydz86.idolglow.productpackage.wishcategory.application.WishCategoryCommandService
import com.sleekydz86.idolglow.productpackage.wishcategory.application.WishCategoryQueryService
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryRequest
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class WishCategoryGraphQlController(
    private val wishCategoryQueryService: WishCategoryQueryService,
    private val wishCategoryCommandService: WishCategoryCommandService,
) {
    @QueryMapping
    fun wishCategories(): List<WishCategoryResponse> = wishCategoryQueryService.findPublicCategories()

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @QueryMapping
    fun adminWishCategories(): List<WishCategoryResponse> = wishCategoryQueryService.findAllCategories()

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @MutationMapping
    fun createWishCategory(
        @Argument input: WishCategoryRequest,
    ): WishCategoryResponse = wishCategoryCommandService.create(input)

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @MutationMapping
    fun updateWishCategory(
        @Argument id: Long,
        @Argument input: WishCategoryRequest,
    ): WishCategoryResponse = wishCategoryCommandService.update(id, input)

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @MutationMapping
    fun setWishCategoryVisible(
        @Argument id: Long,
        @Argument visible: Boolean,
    ): WishCategoryResponse = wishCategoryCommandService.changeVisibility(id, visible)
}
