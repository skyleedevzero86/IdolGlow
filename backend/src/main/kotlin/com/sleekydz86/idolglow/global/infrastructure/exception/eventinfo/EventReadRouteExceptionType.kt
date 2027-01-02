package com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class EventReadRouteExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    SOURCE_INVALID("EVENT_READ_SOURCE_INVALID", "읽는 곳은 ORIGINAL 또는 PROJECTION 이어야 합니다.", BAD_REQUEST_STATUS),
    REASON_INVALID(
        "EVENT_READ_REASON_INVALID",
        "사유는 줄바꿈 없이 1자 이상 300자 이하로 입력해 주세요.",
        BAD_REQUEST_STATUS,
    ),
    MISMATCH(
        "EVENT_READ_SWITCH_MISMATCH",
        "공연 원본과 조회용 데이터가 달라 전환하지 않았습니다. 대조 결과를 확인해 주세요.",
        CONFLICT_STATUS,
    ),
    STREAM_DISABLED(
        "EVENT_READ_SWITCH_STREAM_DISABLED",
        "변경 전달이 꺼져 있어 조회용 데이터로 전환할 수 없습니다.",
        CONFLICT_STATUS,
    ),
    CONFLICT(
        "EVENT_READ_SWITCH_CONFLICT",
        "다른 관리자가 읽기 경로를 바꾸고 있습니다. 잠시 후 다시 시도해 주세요.",
        CONFLICT_STATUS,
    ),
}

private const val BAD_REQUEST_STATUS = 400
private const val CONFLICT_STATUS = 409
