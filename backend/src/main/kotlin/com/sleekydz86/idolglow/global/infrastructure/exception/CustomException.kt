package com.sleekydz86.idolglow.global.infrastructure.exception

open class CustomException(
    private val customExceptionType: CustomExceptionType,
    cause: Throwable? = null,
) : RuntimeException("[${customExceptionType.errorCode}]: ${customExceptionType.message}", cause) {
    fun getExceptionType(): CustomExceptionType = customExceptionType
}
