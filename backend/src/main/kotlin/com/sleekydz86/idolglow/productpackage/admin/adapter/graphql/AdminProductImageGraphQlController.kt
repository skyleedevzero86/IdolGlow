package com.sleekydz86.idolglow.productpackage.admin.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.graphql.asGraphQlId
import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlIdLong
import com.sleekydz86.idolglow.productpackage.product.application.ProductImageCommandService
import com.sleekydz86.idolglow.productpackage.product.application.ProductImageQueryService
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageResult
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
@PreAuthorize("hasRole('ADMIN')")
class AdminProductImageGraphQlController(
    private val commandService: ProductImageCommandService,
    private val queryService: ProductImageQueryService,
) {
    @QueryMapping
    fun adminProductImages(
        @Argument productId: String,
    ): List<ProductImageGraphQlResponse> =
        queryService.list(productId.toGraphQlIdLong("productId")).map(ProductImageGraphQlResponse::from)

    @MutationMapping
    fun deleteAdminProductImage(
        @Argument productId: String,
        @Argument imageId: String,
    ): List<ProductImageGraphQlResponse> =
        commandService
            .delete(productId.toGraphQlIdLong("productId"), imageId.toGraphQlIdLong("imageId"))
            .map(ProductImageGraphQlResponse::from)
}

data class ProductImageGraphQlResponse(
    val id: String,
    val url: String,
    val sortOrder: Int,
    val originalFilename: String,
    val fileSize: String,
) {
    companion object {
        fun from(result: ProductImageResult): ProductImageGraphQlResponse =
            ProductImageGraphQlResponse(
                id = result.id.asGraphQlId(),
                url = result.url,
                sortOrder = result.sortOrder,
                originalFilename = result.originalFilename,
                fileSize = result.fileSize.toString(),
            )
    }
}
