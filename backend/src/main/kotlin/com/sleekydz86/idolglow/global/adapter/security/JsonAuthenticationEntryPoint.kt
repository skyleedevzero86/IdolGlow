package com.sleekydz86.idolglow.global.adapter.security

import com.sleekydz86.idolglow.global.infrastructure.exception.ExceptionResponse
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.MediaType
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

@Component
class JsonAuthenticationEntryPoint(
    private val objectMapper: ObjectMapper,
) : AuthenticationEntryPoint {
    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        val blocked = authException.authenticationRequest as? BlockedAccountAuthentication
        val reason = blocked?.reason ?: AuthExceptionType.UNAUTHENTICATED
        response.status = reason.httpStatusCode
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        response.writer.write(
            objectMapper.writeValueAsString(
                ExceptionResponse(name = reason.name, errorCode = reason.errorCode, message = reason.message),
            ),
        )
    }
}
