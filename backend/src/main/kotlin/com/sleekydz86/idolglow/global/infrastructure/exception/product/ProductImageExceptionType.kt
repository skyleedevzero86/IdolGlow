package com.sleekydz86.idolglow.global.infrastructure.exception.product

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ProductImageExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    EMPTY("PRODUCT_IMAGE_EMPTY", "빈 파일은 올릴 수 없습니다.", BAD_REQUEST),
    TOO_LARGE("PRODUCT_IMAGE_TOO_LARGE", "이미지는 한 장에 10MB까지 올릴 수 있습니다.", BAD_REQUEST),
    INVALID_FORMAT("PRODUCT_IMAGE_INVALID_FORMAT", "PNG, JPG, GIF, WEBP 이미지만 올릴 수 있습니다.", BAD_REQUEST),
    LIMIT_EXCEEDED("PRODUCT_IMAGE_LIMIT_EXCEEDED", "상품 이미지는 10장까지 둘 수 있습니다.", BAD_REQUEST),
    NOT_FOUND("PRODUCT_IMAGE_NOT_FOUND", "상품 이미지를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    STORAGE_UNAVAILABLE(
        "PRODUCT_IMAGE_STORAGE_UNAVAILABLE",
        "이미지 저장소를 쓸 수 없습니다. 잠시 뒤 다시 시도해 주세요.",
        SERVICE_UNAVAILABLE,
    ),
}

private const val BAD_REQUEST = 400
private const val NOT_FOUND_STATUS = 404
private const val SERVICE_UNAVAILABLE = 503
