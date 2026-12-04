package com.sleekydz86.idolglow.productpackage.qna.adapter.web

import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaCommandService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaQueryService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaViewerResolver
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "상품 Q&A", description = "상품 질문 목록·쓰기·고치기·지우기")
@RestController
@RequestMapping("/products/{productId}/qnas")
class ProductQnaController(
    private val productQnaQueryService: ProductQnaQueryService,
    private val productQnaCommandService: ProductQnaCommandService,
    private val productQnaViewerResolver: ProductQnaViewerResolver,
) {
    @Operation(summary = "상품 질문 목록", description = "누구나. 최신순 10개씩. 비공개 질문은 작성자·OPERATOR·ADMIN 에게만 본문과 답변을 준다")
    @GetMapping
    fun findQnas(
        @PathVariable productId: Long,
        @RequestParam(required = false) page: Int?,
    ): ResponseEntity<ProductQnaPageResponse> =
        ResponseEntity.ok(productQnaQueryService.findProductQnas(productId, page, productQnaViewerResolver.current()))

    @Operation(summary = "상품 질문 쓰기", description = "로그인 회원. 1~500자, 비공개를 고를 수 있다")
    @PostMapping
    fun ask(
        @PathVariable productId: Long,
        @RequestBody request: ProductQnaRequest,
    ): ResponseEntity<ProductQnaResponse> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(productQnaCommandService.ask(productId, productQnaViewerResolver.requireLoggedIn(), request))

    @Operation(summary = "내 질문 고치기", description = "작성자만, 답변 전까지. 답변 뒤에는 409")
    @PutMapping("/{qnaId}")
    fun edit(
        @PathVariable productId: Long,
        @PathVariable qnaId: Long,
        @RequestBody request: ProductQnaRequest,
    ): ResponseEntity<ProductQnaResponse> =
        ResponseEntity.ok(
            productQnaCommandService.edit(productId, qnaId, productQnaViewerResolver.requireLoggedIn(), request),
        )

    @Operation(summary = "질문 지우기", description = "작성자는 답변 전까지, OPERATOR·ADMIN 은 언제나. 직원이 남의 질문을 지우면 관리자 기록을 남긴다")
    @DeleteMapping("/{qnaId}")
    fun delete(
        @PathVariable productId: Long,
        @PathVariable qnaId: Long,
    ): ResponseEntity<Void> {
        productQnaCommandService.delete(productId, qnaId, productQnaViewerResolver.requireLoggedIn())
        return ResponseEntity.noContent().build()
    }
}
