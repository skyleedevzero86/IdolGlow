package com.sleekydz86.idolglow.productpackage.qna.adapter.graphql

import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaCommandService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaQueryService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaViewerResolver
import com.sleekydz86.idolglow.productpackage.qna.application.dto.AdminProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaAnswerRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaResponse
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class ProductQnaGraphQlController(
    private val productQnaQueryService: ProductQnaQueryService,
    private val productQnaCommandService: ProductQnaCommandService,
    private val productQnaViewerResolver: ProductQnaViewerResolver,
) {
    @QueryMapping
    fun productQnas(
        @Argument productId: Long,
        @Argument page: Int?,
    ): ProductQnaPageResponse =
        productQnaQueryService.findProductQnas(productId, page, productQnaViewerResolver.current())

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @QueryMapping
    fun adminPendingProductQnas(
        @Argument page: Int?,
        @Argument keyword: String?,
    ): AdminProductQnaPageResponse = productQnaQueryService.findPending(page, keyword)

    @MutationMapping
    fun createProductQna(
        @Argument productId: Long,
        @Argument input: ProductQnaRequest,
    ): ProductQnaResponse = productQnaCommandService.ask(productId, productQnaViewerResolver.requireLoggedIn(), input)

    @MutationMapping
    fun updateProductQna(
        @Argument productId: Long,
        @Argument id: Long,
        @Argument input: ProductQnaRequest,
    ): ProductQnaResponse =
        productQnaCommandService.edit(productId, id, productQnaViewerResolver.requireLoggedIn(), input)

    @MutationMapping
    fun deleteProductQna(
        @Argument productId: Long,
        @Argument id: Long,
    ): Boolean {
        productQnaCommandService.delete(productId, id, productQnaViewerResolver.requireLoggedIn())
        return true
    }

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @MutationMapping
    fun answerProductQna(
        @Argument id: Long,
        @Argument answer: String,
    ): ProductQnaResponse =
        productQnaCommandService.answer(id, productQnaViewerResolver.requireLoggedIn(), ProductQnaAnswerRequest(answer))

    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @MutationMapping
    fun updateProductQnaAnswer(
        @Argument id: Long,
        @Argument answer: String,
    ): ProductQnaResponse =
        productQnaCommandService.editAnswer(
            id,
            productQnaViewerResolver.requireLoggedIn(),
            ProductQnaAnswerRequest(answer),
        )
}
