package com.sleekydz86.idolglow.productpackage.qna.adapter.web

import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaCommandService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaQueryService
import com.sleekydz86.idolglow.productpackage.qna.application.ProductQnaViewerResolver
import com.sleekydz86.idolglow.productpackage.qna.application.dto.AdminProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaAnswerRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 상품 Q&A", description = "답변 대기 질문 보기와 답변")
@RestController
@RequestMapping("/admin/product-qnas")
@PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
class AdminProductQnaController(
    private val productQnaQueryService: ProductQnaQueryService,
    private val productQnaCommandService: ProductQnaCommandService,
    private val productQnaViewerResolver: ProductQnaViewerResolver,
) {
    @Operation(
        summary = "답변 대기 질문",
        description = "OPERATOR 또는 ADMIN. 모든 상품, 오래된 순 20개씩, 비공개 본문 포함. keyword 는 질문·상품 이름·닉네임 검색, 50자 이하",
    )
    @GetMapping("/pending")
    fun findPending(
        @RequestParam(required = false) page: Int?,
        @RequestParam(required = false) keyword: String?,
    ): ResponseEntity<AdminProductQnaPageResponse> =
        ResponseEntity.ok(productQnaQueryService.findPending(page, keyword))

    @Operation(summary = "답변 달기", description = "OPERATOR 또는 ADMIN. 1~1000자, 이미 답변했으면 409")
    @PostMapping("/{qnaId}/answer")
    fun answer(
        @PathVariable qnaId: Long,
        @RequestBody request: ProductQnaAnswerRequest,
    ): ResponseEntity<ProductQnaResponse> =
        ResponseEntity.ok(productQnaCommandService.answer(qnaId, productQnaViewerResolver.requireLoggedIn(), request))

    @Operation(summary = "답변 고치기", description = "OPERATOR 또는 ADMIN. 답변이 없으면 404")
    @PutMapping("/{qnaId}/answer")
    fun editAnswer(
        @PathVariable qnaId: Long,
        @RequestBody request: ProductQnaAnswerRequest,
    ): ResponseEntity<ProductQnaResponse> =
        ResponseEntity.ok(
            productQnaCommandService.editAnswer(qnaId, productQnaViewerResolver.requireLoggedIn(), request),
        )
}
