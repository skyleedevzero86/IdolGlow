package com.sleekydz86.idolglow.productpackage.product.application.dto

import com.sleekydz86.idolglow.image.domain.Image
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "상품 이미지 한 장")
data class ProductImageResult(
    @field:Schema(description = "이미지 번호", example = "12")
    val id: Long,
    @field:Schema(description = "공개 주소", example = "https://cdn.example.com/catalog/products/1/a.webp")
    val url: String,
    @field:Schema(description = "순서. 0 이 썸네일", example = "0")
    val sortOrder: Int,
    @field:Schema(description = "올릴 때의 파일 이름", example = "front.webp")
    val originalFilename: String,
    @field:Schema(description = "바이트 크기", example = "204800")
    val fileSize: Long,
) {
    companion object {
        fun from(image: Image): ProductImageResult =
            ProductImageResult(image.id, image.url, image.sortOrder, image.originalFilename, image.fileSize)
    }
}

data class ProductImageUpload(
    val bytes: ByteArray,
    val originalFilename: String?,
)

data class StagedProductImage(
    val key: String,
    val url: String,
    val fileSize: Long,
    val originalFilename: String,
)
