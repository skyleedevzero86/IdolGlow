package com.sleekydz86.idolglow.global.infrastructure.exception

import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import jakarta.persistence.EntityNotFoundException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

class ApiErrorsTest {
    @Test
    @DisplayName("G1 업무 예외는 예외 종류의 상태와 errorCode와 문구를 그대로 쓴다")
    fun customException() {
        // given
        val exception = CustomException(AuthExceptionType.UNAUTHENTICATED)

        // when
        val error = ApiErrors.from(exception)

        // then
        assertEquals(ApiError(401, "AuthExceptionType", "UNAUTHENTICATED", "로그인이 필요합니다."), error)
    }

    @Test
    @DisplayName("G1 잘못된 값은 400과 BAD_REQUEST, 상태 충돌은 409와 CONFLICT다")
    fun illegalArgumentAndState() {
        // given
        val argument = IllegalArgumentException("값이 틀렸습니다.")
        val state = IllegalStateException("이미 처리됐습니다.")

        // when
        val argumentError = ApiErrors.from(argument)
        val stateError = ApiErrors.from(state)

        // then
        assertEquals(ApiError(400, "BAD_REQUEST", "BAD_REQUEST", "값이 틀렸습니다."), argumentError)
        assertEquals(ApiError(409, "CONFLICT", "CONFLICT", "이미 처리됐습니다."), stateError)
    }

    @Test
    @DisplayName("G1 지정 상태 예외는 그 상태 이름을 errorCode로 쓴다")
    fun responseStatus() {
        // given
        val exception = ResponseStatusException(HttpStatus.FORBIDDEN, "권한이 없습니다.")

        // when
        val error = ApiErrors.from(exception)

        // then
        assertEquals(ApiError(403, "FORBIDDEN", "FORBIDDEN", "권한이 없습니다."), error)
    }

    @Test
    @DisplayName("G1 대상 없음은 원래 문구를 숨기고 정해진 문구를 쓴다")
    fun entityNotFoundHidesDetail() {
        // given
        val exception = EntityNotFoundException("users id=7 없음")

        // when
        val error = ApiErrors.from(exception)

        // then
        assertEquals(ApiError(404, "NOT_FOUND", "NOT_FOUND", "대상을 찾을 수 없습니다."), error)
    }

    @Test
    @DisplayName("G1 DB 제약 위반은 400과 BAD_REQUEST이고 DB 원문을 보이지 않는다")
    fun dataIntegrityHidesDetail() {
        // given
        val exception = DataIntegrityViolationException("duplicate key value violates unique constraint uk_secret")

        // when
        val error = ApiErrors.from(exception)

        // then
        assertEquals(ApiError(400, "DATA_INTEGRITY_VIOLATION", "BAD_REQUEST", "데이터 제약 조건으로 저장할 수 없습니다."), error)
    }

    @Test
    @DisplayName("G8 정해지지 않은 예외는 규칙 밖이라 null이다")
    fun unknownException() {
        // given
        val exception = UnsupportedOperationException("내부 정보")

        // when
        val error = ApiErrors.from(exception)

        // then
        assertNull(error)
    }
}
