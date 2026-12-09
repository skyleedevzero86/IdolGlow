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
