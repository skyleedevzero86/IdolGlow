package com.sleekydz86.idolglow.global.infrastructure.exception

private const val CONFLICT = 409

enum class UserExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    INVALID_NICKNAME(
        "INVALID_NICKNAME",
        "닉네임은 2~10자의 한글·영문 또는 숫자만 가능합니다.",
        400,
    ),

    INVALID_EMAIL(
        "INVALID_EMAIL",
        "올바른 이메일 주소를 입력해 주세요.",
        400,
    ),
    INVALID_PROFILE_IMAGE_URL(
        "INVALID_PROFILE_IMAGE_URL",
        "프로필 이미지는 http 또는 https URL 이어야 합니다.",
        400,
    ),

    EMAIL_ALREADY_REGISTERED(
        "EMAIL_ALREADY_REGISTERED",
        "이미 가입된 이메일입니다.",
        409,
    ),

    NICKNAME_ALREADY_REGISTERED(
        "NICKNAME_ALREADY_REGISTERED",
        "등록된 별명입니다.",
        409,
    ),

    SIGNUP_PASSWORD_POLICY(
        "SIGNUP_PASSWORD_POLICY",
        "비밀번호는 8자 이상이며 영문과 숫자를 각각 1자 이상 포함해야 합니다.",
        400,
    ),

    SIGNUP_PASSWORD_REQUIRED(
        "SIGNUP_PASSWORD_REQUIRED",
        "비밀번호를 입력해 주세요.",
        400,
    ),

    PROFILE_IMAGE_INVALID_TYPE(
        "PROFILE_IMAGE_INVALID_TYPE",
        "프로필 이미지는 JPEG, PNG, WebP 형식만 업로드할 수 있습니다.",
        400,
    ),

    PROFILE_IMAGE_TOO_LARGE(
        "PROFILE_IMAGE_TOO_LARGE",
        "프로필 이미지는 5MB 이하여야 합니다.",
        400,
    ),

    PROFILE_IMAGE_STORAGE_UNAVAILABLE(
        "PROFILE_IMAGE_STORAGE_UNAVAILABLE",
        "이미지 저장소(MinIO)에 연결하거나 버킷을 준비하지 못했습니다. MinIO 실행·버킷 설정을 확인한 뒤 다시 시도해 주세요.",
        503,
    ),

    PASSWORD_CHANGE_NOT_SUPPORTED(
        "PASSWORD_CHANGE_NOT_SUPPORTED",
        "이 계정은 비밀번호로 로그인하지 않습니다. 비밀번호를 변경할 수 없습니다.",
        400,
    ),

    CURRENT_PASSWORD_INCORRECT(
        "CURRENT_PASSWORD_INCORRECT",
        "현재 비밀번호가 올바르지 않습니다.",
        400,
    ),

    WITHDRAW_BLOCKED_BY_RESERVATION(
        "WITHDRAW_BLOCKED_BY_RESERVATION",
        "이용 전인 예약이 있어 탈퇴할 수 없습니다. 예약을 먼저 취소해 주세요.",
        CONFLICT,
    ),

    WITHDRAW_BLOCKED_BY_SUBSCRIPTION(
        "WITHDRAW_BLOCKED_BY_SUBSCRIPTION",
        "이용 중인 이용권이 있어 탈퇴할 수 없습니다. " +
            "자동 갱신 중이면 먼저 해지 예약을 하고, 이용 기간이 끝난 뒤 다시 시도해 주세요.",
        CONFLICT,
    ),

    WITHDRAW_BLOCKED_LAST_ADMIN(
        "WITHDRAW_BLOCKED_LAST_ADMIN",
        "마지막 관리자는 탈퇴할 수 없습니다.",
        CONFLICT,
    ),

    ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED(
        "ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED",
        "지금 상태에서는 바꿀 수 없는 계정 상태입니다.",
        CONFLICT,
    ),
}
