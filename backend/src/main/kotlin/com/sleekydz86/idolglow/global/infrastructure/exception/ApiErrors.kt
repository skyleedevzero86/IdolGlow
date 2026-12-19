package com.sleekydz86.idolglow.global.infrastructure.exception

import jakarta.persistence.EntityNotFoundException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.server.ResponseStatusException

data class ApiError(
    val status: Int,
    val name: String,
    val errorCode: String,
    val message: String,
) {
    fun toResponse(): ExceptionResponse = ExceptionResponse(name = name, errorCode = errorCode, message = message)
}

object ApiErrors {
    val unexpected: ApiError =
        ApiError(
            status = HttpStatus.INTERNAL_SERVER_ERROR.value(),
            name = "INTERNAL_SERVER_ERROR",
            errorCode = "INTERNAL_SERVER_ERROR",
            message = "서버 내부 오류가 발생했습니다.",
        )

    fun responseOf(exception: Throwable): ResponseEntity<ExceptionResponse> {
        val error = from(exception) ?: unexpected
        return ResponseEntity.status(error.status).body(error.toResponse())
    }

    fun from(exception: Throwable): ApiError? =
        when (exception) {
            is CustomException -> fromCustom(exception.getExceptionType(), exception.detail)
            is IllegalArgumentException -> badRequest("BAD_REQUEST", exception.message ?: "잘못된 요청입니다.")
            is IllegalStateException -> conflict(exception.message ?: "요청을 처리할 수 없습니다.")
            is ResponseStatusException -> fromResponseStatus(exception)
            is EntityNotFoundException -> notFound("대상을 찾을 수 없습니다.")
            is DataIntegrityViolationException -> badRequest("DATA_INTEGRITY_VIOLATION", integrityMessage(exception))
            else -> null
        }

    private fun fromCustom(
        type: CustomExceptionType,
        detail: String?,
    ): ApiError =
        ApiError(
            status = type.httpStatusCode,
            name = type::class.simpleName ?: type.errorCode,
            errorCode = type.errorCode,
            message = listOfNotNull(type.message, detail).joinToString(" "),
        )

    private fun badRequest(
        name: String,
        message: String,
    ): ApiError = ApiError(HttpStatus.BAD_REQUEST.value(), name, "BAD_REQUEST", message)

    private fun conflict(message: String): ApiError =
        ApiError(HttpStatus.CONFLICT.value(), "CONFLICT", "CONFLICT", message)

    private fun notFound(message: String): ApiError =
        ApiError(HttpStatus.NOT_FOUND.value(), "NOT_FOUND", "NOT_FOUND", message)

    private fun fromResponseStatus(exception: ResponseStatusException): ApiError {
        val code = exception.statusCode.value()
        val status = HttpStatus.values().find { it.value() == code } ?: HttpStatus.INTERNAL_SERVER_ERROR
        return ApiError(status.value(), status.name, status.name, exception.reason ?: status.reasonPhrase)
    }

    private fun integrityMessage(exception: DataIntegrityViolationException): String {
        val detail = exception.mostSpecificCause.message ?: exception.message.orEmpty()
        val tooLong =
            detail.contains("too long", ignoreCase = true) ||
                detail.contains("character varying", ignoreCase = true) ||
                detail.contains("Data too long", ignoreCase = true)
        return if (tooLong) {
            "저장할 텍스트가 DB 컬럼 길이를 초과했습니다. 백엔드 재기동으로 Flyway editor_documents.introduction 확장 적용됐는지 확인하세요."
        } else {
            "데이터 제약 조건으로 저장할 수 없습니다."
        }
    }
}
