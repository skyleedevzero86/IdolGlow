package com.sleekydz86.idolglow.global.infrastructure.exception.product

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ProductSaleExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    NOT_ON_SALE("PRODUCT_NOT_ON_SALE", "지금은 이 상품의 판매 기간이 아닙니다.", CONFLICT),
}

private const val CONFLICT = 409
