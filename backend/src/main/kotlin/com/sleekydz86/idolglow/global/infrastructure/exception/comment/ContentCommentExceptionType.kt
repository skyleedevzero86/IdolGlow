package com.sleekydz86.idolglow.global.infrastructure.exception.comment

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ContentCommentExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    COMMENT_NOT_FOUND(
        "CONTENT_COMMENT_NOT_FOUND",
        "댓글을 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    NOT_COMMENT_OWNER(
        "CONTENT_COMMENT_NOT_OWNER",
        "본인이 작성한 댓글만 수정하거나 삭제할 수 있습니다.",
        FORBIDDEN,
    ),
    SELF_REACTION(
        "COMMENT_SELF_REACTION",
        "내 댓글은 평가할 수 없습니다.",
        BAD_REQUEST,
    ),
    SELF_REPORT(
        "COMMENT_SELF_REPORT",
        "내 댓글은 신고할 수 없습니다.",
        BAD_REQUEST,
    ),
    ALREADY_REPORTED(
        "COMMENT_ALREADY_REPORTED",
        "이미 신고한 댓글입니다.",
        CONFLICT,
    ),
    REPORT_REASON_TOO_LONG(
        "COMMENT_REPORT_REASON_TOO_LONG",
        "신고 사유는 200자 이하로 적어 주세요.",
        BAD_REQUEST,
    ),
    IMAGE_STORAGE_UNAVAILABLE(
        "CONTENT_COMMENT_IMAGE_STORAGE_UNAVAILABLE",
        "이미지 업로드 스토리지를 사용할 수 없습니다.",
        SERVICE_UNAVAILABLE,
    ),
}

private const val BAD_REQUEST = 400
private const val FORBIDDEN = 403
private const val NOT_FOUND = 404
private const val CONFLICT = 409
private const val SERVICE_UNAVAILABLE = 503
