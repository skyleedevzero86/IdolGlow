package com.sleekydz86.idolglow.global.infrastructure.exception.auth

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class AuthExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    UNAUTHENTICATED(
        "UNAUTHENTICATED",
        "로그인이 필요합니다.",
        401,
    ),

    INVALID_AUTH_PRINCIPAL(
        "INVALID_AUTH_PRINCIPAL",
        "인증 정보가 올바르지 않습니다.",
        401,
    ),

    INVALID_REFRESH_TOKEN(
        "INVALID_REFRESH_TOKEN",
        "유효하지 않은 리프레시 토큰입니다.",
        401,
    ),

    INVALID_TOKEN_TYPE(
        "INVALID_TOKEN_TYPE",
        "토큰 타입이 올바르지 않습니다.",
        401,
    ),

    INVALID_REFRESH_CSRF(
        "INVALID_REFRESH_CSRF",
        "새로고침 요청 검증에 실패했습니다.",
        403,
    ),

    USER_NOT_FOUND(
        "USER_NOT_FOUND",
        "사용자를 찾을 수 없습니다.",
        404,
    ),

    ACCOUNT_WITHDRAWN(
        "ACCOUNT_WITHDRAWN",
        "탈퇴한 계정입니다. 다시 이용하려면 관리자에게 문의해 주세요.",
        FORBIDDEN_STATUS,
    ),

    ACCOUNT_SUSPENDED(
        "ACCOUNT_SUSPENDED",
        "정지된 계정입니다. 관리자에게 문의해 주세요.",
        FORBIDDEN_STATUS,
    ),

    ACCOUNT_REJECTED(
        "ACCOUNT_REJECTED",
        "가입이 거절된 계정입니다. 관리자에게 문의해 주세요.",
        FORBIDDEN_STATUS,
    ),

    KAKAO_EMAIL_REQUIRED(
        "KAKAO_EMAIL_REQUIRED",
        "카카오 이메일 제공에 동의하고 인증된 이메일이 있어야 가입할 수 있습니다.",
        BAD_REQUEST_STATUS,
    ),

    NAVER_EMAIL_REQUIRED(
        "NAVER_EMAIL_REQUIRED",
        "네이버 이메일 제공에 동의해야 가입할 수 있습니다.",
        BAD_REQUEST_STATUS,
    ),

    SOCIAL_LINK_REQUIRED(
        "SOCIAL_LINK_REQUIRED",
        "같은 이메일로 가입한 계정이 있습니다. 기존 방법으로 로그인한 뒤 내 정보에서 SNS 계정을 연결해 주세요.",
        CONFLICT_STATUS,
    ),

    SOCIAL_ACCOUNT_ALREADY_LINKED(
        "SOCIAL_ACCOUNT_ALREADY_LINKED",
        "이미 다른 회원에 연결된 SNS 계정입니다.",
        CONFLICT_STATUS,
    ),

    SOCIAL_PROVIDER_ALREADY_LINKED(
        "SOCIAL_PROVIDER_ALREADY_LINKED",
        "이 SNS 의 다른 계정이 이미 연결되어 있습니다.",
        CONFLICT_STATUS,
    ),

    LOGIN_ATTEMPTS_EXCEEDED(
        "LOGIN_ATTEMPTS_EXCEEDED",
        "로그인을 여러 번 실패했습니다. 잠시 뒤 다시 시도해 주세요.",
        TOO_MANY_REQUESTS_STATUS,
    ),
}

class LoginAttemptsExceededException(
    val retryAfterSeconds: Long,
) : CustomException(AuthExceptionType.LOGIN_ATTEMPTS_EXCEEDED)

private const val BAD_REQUEST_STATUS = 400
private const val FORBIDDEN_STATUS = 403
private const val CONFLICT_STATUS = 409
private const val TOO_MANY_REQUESTS_STATUS = 429
