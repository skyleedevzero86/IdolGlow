package com.sleekydz86.idolglow.global.infrastructure.exception.qna

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ProductQnaExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    PRODUCT_NOT_FOUND("PRODUCT_QNA_PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다.", NOT_FOUND_STATUS),
    NOT_FOUND("PRODUCT_QNA_NOT_FOUND", "질문을 찾을 수 없습니다.", NOT_FOUND_STATUS),
    ANSWER_NOT_FOUND("PRODUCT_QNA_ANSWER_NOT_FOUND", "아직 답변이 없는 질문입니다.", NOT_FOUND_STATUS),
    ALREADY_ANSWERED("PRODUCT_QNA_ALREADY_ANSWERED", "이미 답변한 질문입니다.", CONFLICT_STATUS),
    FORBIDDEN("PRODUCT_QNA_FORBIDDEN", "이 질문을 고치거나 지울 수 없습니다.", FORBIDDEN_STATUS),
}

private const val NOT_FOUND_STATUS = 404
private const val CONFLICT_STATUS = 409
private const val FORBIDDEN_STATUS = 403
