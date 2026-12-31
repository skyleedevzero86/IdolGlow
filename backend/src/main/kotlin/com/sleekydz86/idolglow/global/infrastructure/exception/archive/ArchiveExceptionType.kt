package com.sleekydz86.idolglow.global.infrastructure.exception.archive

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ArchiveExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    CLASSIFICATION_INVALID(
        "ARCHIVE_CLASSIFICATION_INVALID",
        "아카이브 묶음과 하위 메뉴가 맞지 않습니다.",
        BAD_REQUEST_STATUS,
    ),
    ARTICLE_NOT_FOUND("ARCHIVE_ARTICLE_NOT_FOUND", "기사를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    SCHOOL_INVALID("ARCHIVE_SCHOOL_INVALID", "학교 정보가 올바르지 않습니다.", BAD_REQUEST_STATUS),
    SCHOOL_NOT_FOUND("ARCHIVE_SCHOOL_NOT_FOUND", "학교를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    GUIDE_PLACE_INVALID("ARCHIVE_GUIDE_PLACE_INVALID", "안내 장소 정보가 올바르지 않습니다.", BAD_REQUEST_STATUS),
    GUIDE_PLACE_NOT_FOUND("ARCHIVE_GUIDE_PLACE_NOT_FOUND", "안내 장소를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    GUIDE_PLACE_DUPLICATE(
        "ARCHIVE_GUIDE_PLACE_DUPLICATE",
        "같은 종류에 같은 고유 이름의 안내 장소가 이미 있습니다.",
        CONFLICT_STATUS,
    ),
    GUIDE_PLACE_IN_USE(
        "ARCHIVE_GUIDE_PLACE_IN_USE",
        "동네가 남아 있는 지역은 지울 수 없습니다.",
        CONFLICT_STATUS,
    ),
    PLACE_LINK_KIND_NOT_ALLOWED(
        "ARCHIVE_PLACE_LINK_KIND_NOT_ALLOWED",
        "이 종류의 안내 장소에는 상품을 연결할 수 없습니다.",
        BAD_REQUEST_STATUS,
    ),
    PLACE_PRODUCT_NOT_FOUND("ARCHIVE_PLACE_PRODUCT_NOT_FOUND", "연결할 상품을 찾을 수 없습니다.", NOT_FOUND_STATUS),
    COURSE_INVALID("ARCHIVE_COURSE_INVALID", "강좌 정보가 올바르지 않습니다.", BAD_REQUEST_STATUS),
    COURSE_NOT_ALLOWED(
        "ARCHIVE_COURSE_NOT_ALLOWED",
        "추천 강좌로 분류한 글에만 강좌 정보를 넣을 수 있습니다.",
        BAD_REQUEST_STATUS,
    ),
    COURSE_NOT_FOUND("ARCHIVE_COURSE_NOT_FOUND", "강좌 정보를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    DEAD_LETTER_NOT_FOUND("ARCHIVE_DEAD_LETTER_NOT_FOUND", "실패한 아카이브 변경을 찾을 수 없습니다.", NOT_FOUND_STATUS),
    DEAD_LETTER_ALREADY_REPROCESSED(
        "ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED",
        "이미 다시 처리한 변경입니다.",
        CONFLICT_STATUS,
    ),
    DEAD_LETTER_UNKNOWN_CONSUMER(
        "ARCHIVE_DEAD_LETTER_UNKNOWN_CONSUMER",
        "다시 처리할 처리기를 알 수 없는 변경입니다.",
        CONFLICT_STATUS,
    ),
    DEAD_LETTER_REPROCESS_FAILED(
        "ARCHIVE_DEAD_LETTER_REPROCESS_FAILED",
        "다시 처리에 실패했습니다. 원인을 고친 뒤 다시 시도해 주세요.",
        CONFLICT_STATUS,
    ),
    SEARCH_QUERY_INVALID(
        "ARCHIVE_SEARCH_QUERY_INVALID",
        "검색어는 1자 이상 100자 이하로 입력해 주세요.",
        BAD_REQUEST_STATUS,
    ),
    SEARCH_TARGET_TYPE_INVALID(
        "ARCHIVE_SEARCH_TARGET_TYPE_INVALID",
        "검색 대상 종류는 ARTICLE 또는 SCHOOL 이어야 합니다.",
        BAD_REQUEST_STATUS,
    ),
    SEARCH_DISABLED("ARCHIVE_SEARCH_DISABLED", "아카이브 검색이 꺼져 있습니다.", UNAVAILABLE_STATUS),
    CONTENT_STATUS_INVALID(
        "ARCHIVE_CONTENT_STATUS_INVALID",
        "상태는 DRAFT, PUBLISHED, HIDDEN 중 하나여야 합니다.",
        BAD_REQUEST_STATUS,
    ),
    IMPORT_BUNDLE_INVALID(
        "ARCHIVE_IMPORT_BUNDLE_INVALID",
        "이관 원본 묶음이 올바르지 않습니다. 같은 원본 키가 두 번 있거나 읽을 수 없습니다.",
        CONFLICT_STATUS,
    ),
    IMPORT_REQUEST_INVALID(
        "ARCHIVE_IMPORT_REQUEST_INVALID",
        "이관 요청의 원본 이름이나 묶음 해시가 지금 이관 원본 묶음과 맞지 않습니다.",
        BAD_REQUEST_STATUS,
    ),
    IMPORT_BUNDLE_CHANGED(
        "ARCHIVE_IMPORT_BUNDLE_CHANGED",
        "요청한 뒤 이관 원본 묶음이 바뀌었습니다. 대조를 다시 보고 새로 요청해 주세요.",
        CONFLICT_STATUS,
    ),
    IMPORT_ROW_FAILED(
        "ARCHIVE_IMPORT_ROW_FAILED",
        "이관 중 한 행을 넣지 못해 이번 실행의 변경을 모두 취소했습니다.",
        CONFLICT_STATUS,
    ),
    IMPORT_REVERT_CONFLICT(
        "ARCHIVE_IMPORT_REVERT_CONFLICT",
        "이관 뒤 관리자가 고친 학교가 있어 되돌리기를 멈췄습니다.",
        CONFLICT_STATUS,
    ),
    READ_SOURCE_INVALID(
        "ARCHIVE_READ_SOURCE_INVALID",
        "읽는 곳은 ORIGINAL 또는 PROJECTION 이어야 합니다.",
        BAD_REQUEST_STATUS,
    ),
    READ_REASON_INVALID(
        "ARCHIVE_READ_REASON_INVALID",
        "사유는 줄바꿈 없이 1자 이상 300자 이하로 입력해 주세요.",
        BAD_REQUEST_STATUS,
    ),
    READ_SWITCH_MISMATCH(
        "ARCHIVE_READ_SWITCH_MISMATCH",
        "원본과 조회용 데이터가 달라 전환하지 않았습니다. 대조 결과를 확인해 주세요.",
        CONFLICT_STATUS,
    ),
    READ_SWITCH_STREAM_DISABLED(
        "ARCHIVE_READ_SWITCH_STREAM_DISABLED",
        "변경 전달이 꺼져 있어 조회용 데이터로 전환할 수 없습니다.",
        CONFLICT_STATUS,
    ),
    READ_SWITCH_CONFLICT(
        "ARCHIVE_READ_SWITCH_CONFLICT",
        "다른 관리자가 읽기 경로를 바꾸고 있습니다. 잠시 후 다시 시도해 주세요.",
        CONFLICT_STATUS,
    ),
    SEARCH_FAILED(
        "ARCHIVE_SEARCH_FAILED",
        "아카이브 검색 엔진에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.",
        UNAVAILABLE_STATUS,
    ),
}

private const val BAD_REQUEST_STATUS = 400
private const val NOT_FOUND_STATUS = 404
private const val CONFLICT_STATUS = 409
private const val UNAVAILABLE_STATUS = 503
