package com.sleekydz86.idolglow.productpackage.admin.adapter.web

import com.sleekydz86.idolglow.productpackage.product.application.ProductImageCommandService
import com.sleekydz86.idolglow.productpackage.product.application.ProductImageQueryService
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageResult
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageUpload
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@Tag(name = "관리자 상품 이미지", description = "상품 이미지 올리기·지우기·목록")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/products/{productId}/images")
class AdminProductImageController(
    private val commandService: ProductImageCommandService,
    private val queryService: ProductImageQueryService,
) {
    @Operation(summary = "상품 이미지 목록", description = "순서대로 줍니다. 0번이 썸네일입니다.")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "조회 성공"),
            ApiResponse(responseCode = "404", description = "상품 없음"),
        ],
    )
    @GetMapping
    fun list(
        @PathVariable productId: Long,
    ): List<ProductImageResult> = queryService.list(productId)

    @Operation(
        summary = "상품 이미지 올리기",
        description =
            "files 칸에 여러 장을 담아 보냅니다. PNG·JPG·GIF·WEBP, 장당 10MB, 상품당 10장까지입니다. " +
                "한 장이라도 어긋나면 아무것도 저장하지 않습니다. 저장 뒤 그 상품의 이미지 전체를 줍니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "저장 성공"),
            ApiResponse(
                responseCode = "400",
                description = "PRODUCT_IMAGE_EMPTY·TOO_LARGE·INVALID_FORMAT·LIMIT_EXCEEDED",
            ),
            ApiResponse(responseCode = "404", description = "상품 없음"),
            ApiResponse(responseCode = "503", description = "PRODUCT_IMAGE_STORAGE_UNAVAILABLE"),
        ],
    )
    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun upload(
        @PathVariable productId: Long,
        @RequestPart("files", required = false) files: List<MultipartFile>?,
    ): List<ProductImageResult> =
        commandService.upload(
            productId,
            files.orEmpty().map { ProductImageUpload(it.bytes, it.originalFilename) },
        )

    @Operation(summary = "상품 이미지 지우기", description = "지운 뒤 남은 이미지의 순서를 0부터 다시 매겨 줍니다.")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "지우기 성공"),
            ApiResponse(responseCode = "404", description = "상품 없음 또는 PRODUCT_IMAGE_NOT_FOUND"),
        ],
    )
    @DeleteMapping("/{imageId}")
    fun delete(
        @PathVariable productId: Long,
        @PathVariable imageId: Long,
    ): List<ProductImageResult> = commandService.delete(productId, imageId)
}
