package com.sleekydz86.idolglow.global.infrastructure.exception.ops

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ContentModerationExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    REASON_INVALID(
        "MODERATION_REASON_INVALID",
        "처리 이유는 앞뒤 공백을 뺀 1자 이상 500자 이하로 적어 주세요.",
        BAD_REQUEST,
    ),
    TARGET_NOT_FOUND(
        "MODERATION_TARGET_NOT_FOUND",
        "처리할 콘텐츠를 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    ALREADY_IN_STATE(
        "MODERATION_ALREADY_IN_STATE",
        "콘텐츠가 이미 요청한 가림 상태입니다.",
        CONFLICT,
    ),
    PENDING_EXISTS(
        "MODERATION_PENDING_EXISTS",
        "이 콘텐츠에 아직 끝나지 않은 처리 요청이 있습니다.",
        CONFLICT,
    ),
    REVERT_CONFLICT(
        "MODERATION_REVERT_CONFLICT",
        "적용 뒤 콘텐츠 상태가 바뀌어 되돌릴 수 없습니다.",
        CONFLICT,
    ),
}

private const val BAD_REQUEST = 400
private const val NOT_FOUND = 404
private const val CONFLICT = 409
