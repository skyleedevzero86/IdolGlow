package com.sleekydz86.idolglow.global.infrastructure.exception.wishcategory

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class WishCategoryExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    NOT_FOUND("WISH_CATEGORY_NOT_FOUND", "WISH 분류를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    NAME_DUPLICATED("WISH_CATEGORY_NAME_DUPLICATED", "같은 묶음에 같은 이름의 분류가 이미 있습니다.", CONFLICT_STATUS),
}

private const val NOT_FOUND_STATUS = 404
private const val CONFLICT_STATUS = 409
