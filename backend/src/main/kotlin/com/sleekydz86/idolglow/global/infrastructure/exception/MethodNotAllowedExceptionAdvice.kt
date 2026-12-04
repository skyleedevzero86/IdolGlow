package com.sleekydz86.idolglow.global.infrastructure.exception

import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
class MethodNotAllowedExceptionAdvice {
    private val log = LoggerFactory.getLogger(this::class.java)

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotSupported(
        request: HttpServletRequest,
        exception: HttpRequestMethodNotSupportedException,
    ): ResponseEntity<ExceptionResponse> {
        val allowed = exception.supportedHttpMethods.orEmpty().joinToString(", ") { it.name() }
        log.warn("허용하지 않는 요청 방식: {} {} | 허용={}", request.method, request.requestURI, allowed)
        return ResponseEntity
            .status(HttpStatus.METHOD_NOT_ALLOWED)
            .header(HttpHeaders.ALLOW, allowed)
            .body(
                ExceptionResponse(
                    name = "METHOD_NOT_ALLOWED",
                    errorCode = "METHOD_NOT_ALLOWED",
                    message = "이 주소는 ${request.method} 방식을 지원하지 않습니다. 허용 방식: $allowed",
                ),
            )
    }
}
