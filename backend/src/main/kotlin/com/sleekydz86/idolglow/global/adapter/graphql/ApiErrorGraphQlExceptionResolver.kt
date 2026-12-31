package com.sleekydz86.idolglow.global.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.BlockedAccountAuthentication
import com.sleekydz86.idolglow.global.infrastructure.exception.ApiError
import com.sleekydz86.idolglow.global.infrastructure.exception.ApiErrors
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import graphql.GraphQLError
import graphql.GraphqlErrorBuilder
import graphql.schema.DataFetchingEnvironment
import org.slf4j.LoggerFactory
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter
import org.springframework.graphql.execution.ErrorType
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component

@Component
class ApiErrorGraphQlExceptionResolver : DataFetcherExceptionResolverAdapter() {
    private val log = LoggerFactory.getLogger(this::class.java)

    init {
        isThreadLocalContextAware = true
    }

    override fun resolveToSingleError(
        ex: Throwable,
        env: DataFetchingEnvironment,
    ): GraphQLError? {
        if (ex is AccessDeniedException || ex is AuthenticationException) return blockedAccountError(env)
        val error = ApiErrors.from(ex) ?: unexpected(ex, env)
        log.warn("GraphQL 요청 오류 errorCode={} path={} | {}", error.errorCode, env.executionStepInfo.path, error.message)
        return toGraphQlError(error, env)
    }

    private fun blockedAccountError(env: DataFetchingEnvironment): GraphQLError? {
        val blocked = SecurityContextHolder.getContext().authentication as? BlockedAccountAuthentication ?: return null
        return ApiErrors.from(CustomException(blocked.reason))?.let { toGraphQlError(it, env) }
    }

    private fun unexpected(
        ex: Throwable,
        env: DataFetchingEnvironment,
    ): ApiError {
        log.error("GraphQL 예상하지 못한 오류 executionId={} path={}", env.executionId, env.executionStepInfo.path, ex)
        return ApiErrors.unexpected
    }

    private fun toGraphQlError(
        error: ApiError,
        env: DataFetchingEnvironment,
    ): GraphQLError =
        GraphqlErrorBuilder
            .newError(env)
            .errorType(classify(error.status))
            .message(error.message)
            .extensions(mapOf("errorCode" to error.errorCode, "status" to error.status))
            .build()

    private fun classify(status: Int): ErrorType {
        val httpStatus = HttpStatus.resolve(status) ?: HttpStatus.INTERNAL_SERVER_ERROR
        return when {
            httpStatus == HttpStatus.UNAUTHORIZED -> ErrorType.UNAUTHORIZED
            httpStatus == HttpStatus.FORBIDDEN -> ErrorType.FORBIDDEN
            httpStatus == HttpStatus.NOT_FOUND -> ErrorType.NOT_FOUND
            httpStatus.is4xxClientError -> ErrorType.BAD_REQUEST
            else -> ErrorType.INTERNAL_ERROR
        }
    }
}
