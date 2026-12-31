package com.sleekydz86.idolglow.global.adapter.graphql

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import graphql.GraphQLContext
import graphql.GraphQLError
import graphql.execution.ResultPath
import graphql.language.Field
import graphql.schema.DataFetchingEnvironment
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.graphql.execution.ErrorType
import org.springframework.security.access.AccessDeniedException

class ApiErrorGraphQlExceptionResolverTest {
    private val resolver = ApiErrorGraphQlExceptionResolver()

    @Test
    @DisplayName("로그인 필요 업무 예외는 UNAUTHORIZED 분류와 REST와 같은 errorCode와 401을 준다")
    fun customExceptionCarriesErrorCodeAndStatus() {
        // given
        val exception = CustomException(AuthExceptionType.UNAUTHENTICATED)

        // when
        val errors = resolve(exception)

        // then
        assertEquals(1, errors.size)
        assertEquals(ErrorType.UNAUTHORIZED, errors[0].errorType)
        assertEquals("로그인이 필요합니다.", errors[0].message)
        assertEquals(mapOf("errorCode" to "UNAUTHENTICATED", "status" to 401), errors[0].extensions)
    }

    @Test
    @DisplayName("예상하지 못한 예외는 내부 문구를 숨기고 INTERNAL_SERVER_ERROR와 500을 준다")
    fun unexpectedExceptionHidesDetail() {
        // given
        val exception = UnsupportedOperationException("jdbc:postgresql://내부주소 비밀")

        // when
        val errors = resolve(exception)

        // then
        assertEquals(ErrorType.INTERNAL_ERROR, errors[0].errorType)
        assertEquals("서버 내부 오류가 발생했습니다.", errors[0].message)
        assertEquals("INTERNAL_SERVER_ERROR", errors[0].extensions["errorCode"])
        assertEquals(500, errors[0].extensions["status"])
    }

    @Test
    @DisplayName("권한 예외는 처리하지 않고 Spring Security 처리기에 넘긴다")
    fun securityExceptionIsLeftToSecurityResolver() {
        // given
        val exception = AccessDeniedException("거부")

        // when
        val errors = resolve(exception)

        // then
        assertTrue(errors.isEmpty())
    }

    private fun resolve(exception: Throwable): List<GraphQLError> {
        val env = mockk<DataFetchingEnvironment>(relaxed = true)
        every { env.graphQlContext } returns GraphQLContext.newContext().build()
        every { env.field } returns Field.newField("createReservation").build()
        every { env.executionStepInfo.path } returns ResultPath.rootPath().segment("createReservation")
        return resolver.resolveException(exception, env).block().orEmpty()
    }
}
