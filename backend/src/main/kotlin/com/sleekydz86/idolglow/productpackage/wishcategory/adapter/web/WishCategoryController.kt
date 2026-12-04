package com.sleekydz86.idolglow.productpackage.wishcategory.adapter.web

import com.sleekydz86.idolglow.productpackage.wishcategory.application.WishCategoryCommandService
import com.sleekydz86.idolglow.productpackage.wishcategory.application.WishCategoryQueryService
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryRequest
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryResponse
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryVisibilityRequest
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@Tag(name = "WISH 분류", description = "WISH 화면 분류 조회와 관리자 분류 관리")
@RestController
class WishCategoryController(
    private val wishCategoryQueryService: WishCategoryQueryService,
    private val wishCategoryCommandService: WishCategoryCommandService,
) {
    @Operation(summary = "공개 WISH 분류 목록", description = "로그인 없이 공개 분류만 묶음·순서·ID 순으로 준다")
    @GetMapping("/wish-categories")
    fun findPublicCategories(): ResponseEntity<List<WishCategoryResponse>> =
        ResponseEntity.ok(wishCategoryQueryService.findPublicCategories())

    @Operation(summary = "관리자 WISH 분류 목록", description = "OPERATOR 또는 ADMIN. 숨긴 분류도 준다")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @GetMapping("/admin/wish-categories")
    fun findAllCategories(): ResponseEntity<List<WishCategoryResponse>> =
        ResponseEntity.ok(wishCategoryQueryService.findAllCategories())

    @Operation(summary = "WISH 분류 추가", description = "OPERATOR 또는 ADMIN. 같은 묶음에 같은 이름이 있으면 409")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @PostMapping("/admin/wish-categories")
    fun create(
        @RequestBody request: WishCategoryRequest,
    ): ResponseEntity<WishCategoryResponse> = ResponseEntity.ok(wishCategoryCommandService.create(request))

    @Operation(summary = "WISH 분류 수정", description = "OPERATOR 또는 ADMIN. 이름·방식·태그·순서·아이콘을 바꾼다")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @PutMapping("/admin/wish-categories/{categoryId}")
    fun update(
        @PathVariable categoryId: Long,
        @RequestBody request: WishCategoryRequest,
    ): ResponseEntity<WishCategoryResponse> =
        ResponseEntity.ok(wishCategoryCommandService.update(categoryId, request))

    @Operation(summary = "WISH 분류 숨기기·보이기", description = "OPERATOR 또는 ADMIN. 지우기 대신 숨긴다")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @PatchMapping("/admin/wish-categories/{categoryId}/visibility")
    fun changeVisibility(
        @PathVariable categoryId: Long,
        @RequestBody request: WishCategoryVisibilityRequest,
    ): ResponseEntity<WishCategoryResponse> =
        ResponseEntity.ok(wishCategoryCommandService.changeVisibility(categoryId, request.visible))
}
